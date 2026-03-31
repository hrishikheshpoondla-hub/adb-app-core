// ============================================================
// antigravity/ai/AntiGravityAI.kt
// ============================================================
package com.guardian.adbnavigator.antigravity.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * AntiGravityAI — natural language → ADB command bridge.
 *
 * The user types or speaks a free-form instruction like:
 *   "scroll down slowly"
 *   "open the notification panel"
 *   "go back three times"
 *   "tap the centre of the screen"
 *   "swipe left twice"
 *
 * This class sends the instruction to Claude (claude-sonnet-4-20250514),
 * which replies with a structured JSON plan of ADB shell commands.
 * The commands are then executed sequentially via AdbConnectionManager.
 */
class AntiGravityAI(private val context: Context) {

    // ── State ─────────────────────────────────────────────────

    sealed class AIState {
        object Idle : AIState()
        object Thinking : AIState()
        data class Ready(val plan: CommandPlan) : AIState()
        data class Executing(val currentStep: Int, val total: Int) : AIState()
        data class Done(val summary: String) : AIState()
        data class Error(val message: String) : AIState()
    }

    data class CommandPlan(
        val steps: List<AdbStep>,
        val summary: String          // human-readable "I will scroll down 3 times"
    )

    data class AdbStep(
        val command: String,         // exact adb shell command string
        val description: String,     // human label, e.g. "Scroll down"
        val delayAfterMs: Long = 200 // wait after execution
    )

    private val _state = MutableStateFlow<AIState>(AIState.Idle)
    val state: StateFlow<AIState> = _state

    private val _history = MutableStateFlow<List<ChatMessage>>(emptyList())
    val history: StateFlow<List<ChatMessage>> = _history

    data class ChatMessage(
        val role: String,    // "user" | "assistant"
        val text: String,
        val isCommand: Boolean = false
    )

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    // ── System Prompt ─────────────────────────────────────────

    private val SYSTEM_PROMPT = """
You are the AI brain of AntiGravity, a module inside ADB Navigator — an Android app
that remotely controls another Android device over Wi-Fi ADB.

The target device screen is 1080x2400 pixels. The user gives you a natural language
instruction describing what they want to do on the remote device.

Your job is to translate the instruction into a precise sequence of ADB shell commands.

RESPOND ONLY WITH VALID JSON. No explanation, no markdown, no backticks.

JSON format:
{
  "summary": "brief human-readable description of what you will do",
  "steps": [
    {
      "command": "input swipe 540 1400 540 900 200",
      "description": "Scroll up",
      "delayAfterMs": 200
    }
  ]
}

COORDINATE REFERENCE (target device 1080x2400):
- Centre: 540, 1200
- Top area: y = 200–600
- Middle area: y = 700–1700
- Bottom area: y = 1800–2300
- Left edge: x = 0–100
- Right edge: x = 980–1080
- Status bar: y = 0–80 (swipe down from here to open notifications)
- Navigation bar: y = 2300–2400

COMMON ADB COMMANDS:
- Scroll up:        input swipe 540 1600 540 800 200
- Scroll down:      input swipe 540 800 540 1600 200
- Fast scroll up:   input swipe 540 2000 540 400 150
- Fast scroll down: input swipe 540 400 540 2000 150
- Swipe left:       input swipe 900 1200 180 1200 200
- Swipe right:      input swipe 180 1200 900 1200 200
- Tap centre:       input tap 540 1200
- Long press:       input swipe 540 1200 540 1200 800
- Back:             input keyevent 4
- Home:             input keyevent 3
- Recents:          input keyevent 187
- Volume up:        input keyevent 24
- Volume down:      input keyevent 25
- Notifications:    input swipe 540 0 540 800 300
- Quick settings:   input swipe 540 0 540 1200 300
- Screen off:       input keyevent 26
- Brightness up:    settings put system screen_brightness 220
- Brightness down:  settings put system screen_brightness 80
- Screenshot:       screencap -p /sdcard/ag_snap.png

RULES:
1. If the user says "N times", repeat the step N times in the steps array.
2. If the user says "slowly", use duration 400ms instead of 200ms.
3. If the user says "fast" or "quickly", use duration 100ms.
4. Infer intent: "go back" = keyevent 4, "go home" = keyevent 3.
5. For ambiguous instructions, pick the most reasonable interpretation.
6. Maximum 10 steps per plan.
7. Always set delayAfterMs to at least 150 for stability.
""".trimIndent()

    // ── Init / Destroy ────────────────────────────────────────

    fun init() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                ttsReady = true
            }
        }
    }

    fun destroy() { tts?.shutdown() }

    // ── Main Entry Point ──────────────────────────────────────

    /**
     * Send a natural language instruction. Returns a CommandPlan or null on failure.
     * Caller should iterate plan.steps and execute each via AdbConnectionManager.shell()
     */
    suspend fun instruct(userText: String): CommandPlan? = withContext(Dispatchers.IO) {
        addMessage("user", userText)
        _state.value = AIState.Thinking

        try {
            val plan = callClaude(userText)
            addMessage("assistant", plan.summary, isCommand = true)
            _state.value = AIState.Ready(plan)
            plan
        } catch (e: Exception) {
            val msg = "AI error: ${e.message}"
            _state.value = AIState.Error(msg)
            addMessage("assistant", msg)
            null
        }
    }

    fun setExecuting(step: Int, total: Int) {
        _state.value = AIState.Executing(step, total)
    }

    fun setDone(summary: String) {
        _state.value = AIState.Done(summary)
        speakIfEnabled(summary)
    }

    fun reset() { _state.value = AIState.Idle }

    fun clearHistory() { _history.value = emptyList() }

    // ── Claude API Call ───────────────────────────────────────

    private fun callClaude(userText: String): CommandPlan {
        val url = URL("https://api.anthropic.com/v1/messages")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("anthropic-version", "2023-06-01")
        conn.doOutput = true
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000

        // Build conversation history for context
        val messagesJson = buildMessagesJson()

        val body = JSONObject().apply {
            put("model", "claude-sonnet-4-20250514")
            put("max_tokens", 1000)
            put("system", SYSTEM_PROMPT)
            put("messages", messagesJson)
        }.toString()

        conn.outputStream.use { it.write(body.toByteArray()) }

        val responseText = conn.inputStream.bufferedReader().readText()
        conn.disconnect()

        return parsePlan(responseText)
    }

    private fun buildMessagesJson(): org.json.JSONArray {
        val arr = org.json.JSONArray()
        // Include last 6 messages for context (3 turns)
        _history.value.takeLast(6).forEach { msg ->
            arr.put(JSONObject().apply {
                put("role", msg.role)
                put("content", msg.text)
            })
        }
        return arr
    }

    private fun parsePlan(rawResponse: String): CommandPlan {
        val root = JSONObject(rawResponse)
        val content = root.getJSONArray("content")
            .getJSONObject(0)
            .getString("text")
            .trim()

        val planJson = JSONObject(content)
        val summary = planJson.getString("summary")
        val stepsArray = planJson.getJSONArray("steps")

        val steps = (0 until stepsArray.length()).map { i ->
            val s = stepsArray.getJSONObject(i)
            AdbStep(
                command = s.getString("command"),
                description = s.getString("description"),
                delayAfterMs = s.optLong("delayAfterMs", 200L)
            )
        }

        return CommandPlan(steps = steps, summary = summary)
    }

    // ── Helpers ───────────────────────────────────────────────

    private fun addMessage(role: String, text: String, isCommand: Boolean = false) {
        _history.value = _history.value + ChatMessage(role, text, isCommand)
    }

    private fun speakIfEnabled(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
    }
}
