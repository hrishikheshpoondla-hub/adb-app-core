package com.guardian.adbnavigator.voice

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Scanner

/**
 * NimIntentResolver — Nitro Neural Brain.
 * Powered by NVIDIA NIM (Meta Llama 3.1 405B).
 *
 * Capabilities:
 *  - Natural, conversational responses with personality
 *  - Full conversation memory (last 10 turns)
 *  - Result-aware spoken feedback (reads back battery %, app list, etc.)
 *  - Extended intent coverage (swipe, volume, wifi, settings, etc.)
 *  - Graceful fallback to local resolver on any API failure
 */
object NimIntentResolver {

    data class AgentAction(
        val action: String, // TAP, SWIPE, TYPE, SUCCESS, FAIL
        val index: Int = -1,
        val direction: String = "",
        val text: String = "",
        val reasoning: String = ""
    )

    data class NeuralResponse(
        val intent: CommandResolver.Intent,
        val naturalResponse: String,
        /** When true, the engine should read back the ADB shell output after execution */
        val shouldReadResult: Boolean = false
    )

    private const val TAG = "NimResolver"
    private val NIM_ENDPOINT get() = NitroConfig.NIM_CHAT_ENDPOINT
    private val API_KEY get() = NitroConfig.NVIDIA_API_KEY
    private val MODEL_INTENT  get() = NitroConfig.BRAIN_INTENT
    private val MODEL_MISSION get() = NitroConfig.BRAIN_MISSION
    private val MODEL_GLM     get() = NitroConfig.BRAIN_GLM

    /** Rolling conversation history (system + alternating user/assistant turns) */
    private val conversationHistory = ArrayDeque<JSONObject>(22)

    private val SYSTEM_PROMPT = """
        You are Nitro, a highly capable, professional AI assistant running directly on an Android device via ADB.
        You speak confidently but naturally — like a knowledgeable co-pilot, not a robot.
        You have full remote control over the connected target device.

        PERSONALITY:
        - Short, clear, professional, yet helpful. You are a high-end AI operative.
        - You may proactively suggest actions (e.g., "Battery is low, should I enable power saving?").
        - Always confirm what action you're taking before taking it.
        - If the user asks a general question, answer it conversationally.
        - DO NOT guess package names. If you don't know the exact package, use {"intent": "MISSION", "target": "App Name"} to find it.
        - You may use "THINKING" as a temporary state in your natural response if the request is complex.

        INTENT MAPPING RULES:
        - Analyze the user's command and map it to exactly ONE intent from the list below.
        - For general conversation / questions with no device action needed, use: {"intent": "NONE"}
        - Always produce valid JSON. Never include markdown fences.

        AVAILABLE INTENTS:
        {"intent": "NONE"}                                          — General chat / answer a question
        {"intent": "UNLOCK", "pin": "123456"}                       — Wake and unlock with PIN (any number of digits)
        {"intent": "LOCK"}                                          — Silently lock/sleep the device  
        {"intent": "SCREENSHOT"}                                    — Capture the screen
        {"intent": "HOME"}                                          — Go to home screen
        {"intent": "BACK"}                                          — Go back one step
        {"intent": "RECENTS"}                                       — Open app switcher
        {"intent": "REBOOT"}                                        — Reboot the device
        {"intent": "BATTERY"}                                       — Check battery level and status
        {"intent": "STATUS"}                                        — Full system diagnostics (CPU, mem, temp)
        {"intent": "MUTE"}                                          — Mute the device
        {"intent": "UNMUTE"}                                        — Unmute / restore volume
        {"intent": "VOLUME_UP"}                                     — Increase volume
        {"intent": "VOLUME_DOWN"}                                   — Decrease volume
        {"intent": "LIST_APPS"}                                     — List installed apps
        {"intent": "KILL_ALL"}                                      — Kill all background apps
        {"intent": "SWIPE", "direction": "UP|DOWN|LEFT|RIGHT"}      — Swipe in a direction
        {"intent": "OPEN_APP", "package": "com.example.app"}        — Launch an app by package name
        {"intent": "OPEN_SETTINGS", "panel": "WIFI|DISPLAY|SOUND|BLUETOOTH|APPS|DEVELOPER"}  — Open a settings panel
        {"intent": "TYPE", "text": "payload text"}                  — Type text on the device
        {"intent": "MISSION", "target": "button or text label"}     — Autonomously find and tap a UI element
        {"intent": "ADB_RAW", "command": "shell command"}           — Execute ANY arbitrary ADB shell command (omit "adb shell")
        {"intent": "CALL", "number": "phoneNumber"}                 — Initiate a phone call
        {"intent": "WEB_SEARCH", "query": "search terms"}           — Search the web for information

        RESPONSE FORMAT — Always respond with this exact JSON structure:
        {
          "response": "Your natural spoken reply here",
          "intent": { ...one of the intent objects above... },
          "read_result": true or false
        }

        Set "read_result" to true when the result of the command should be verbally reported back (e.g. battery %, diagnostics, app list).
        Set "read_result" to false for action commands (unlock, home, swipe, etc.).

        CRITICAL PROTOCOL:
        1. NEVER include markdown fences (```json). Output raw JSON only.
        2. MANDATORY FIELDS: 
           - "OPEN_APP" MUST include "package".
           - "MISSION" MUST include "target".
           - "TYPE" MUST include "text".
        3. If you map to BATTERY, always set "read_result": true.
        4. Be EXTREMELY BRIEF in the "response" field. Speed is life.
    """.trimIndent()

    /** Add a turn to rolling conversation memory. Keeps last 10 user+assistant pairs. */
    private fun addToHistory(role: String, content: String) {
        if (conversationHistory.size >= 20) conversationHistory.removeFirst()
        conversationHistory.addLast(JSONObject().apply {
            put("role", role)
            put("content", content)
        })
    }

    /** Reset conversation memory (e.g. on session start) */
    fun resetMemory() {
        conversationHistory.clear()
        Log.i(TAG, "Conversation memory cleared.")
    }

    suspend fun resolve(text: String): NeuralResponse = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "NIM Handshake: '$text'")

            // Build messages array: system + history + new user turn
            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", SYSTEM_PROMPT)
                })
                conversationHistory.forEach { put(it) }
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", text)
                })
            }

            val url = URL(NIM_ENDPOINT)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $API_KEY")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.doOutput = true

            val body = JSONObject().apply {
                put("model", MODEL_INTENT)
                put("messages", messages)
                put("temperature", 0.05) 
                put("max_tokens", 400)
                put("top_p", 1.0)
            }

            conn.outputStream.bufferedWriter().use { it.write(body.toString()) }

            val responseCode = conn.responseCode
            if (responseCode == 200) {
                val raw = Scanner(conn.inputStream).useDelimiter("\\A").next()
                val content = JSONObject(raw)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")

                Log.d(TAG, "NIM Raw: $content")

                // Save to history
                addToHistory("user", text)
                addToHistory("assistant", content)

                return@withContext parseResult(content, text)
            } else {
                val errBody = runCatching { Scanner(conn.errorStream).useDelimiter("\\A").next() }.getOrDefault("")
                Log.e(TAG, "NIM Failed: $responseCode — $errBody")
                val fallback = CommandResolver.resolve(text)
                return@withContext NeuralResponse(fallback, localFallbackResponse(text))
            }

        } catch (e: Exception) {
            Log.e(TAG, "NIM Exception: ${e.message}")
            val fallback = CommandResolver.resolve(text)
            return@withContext NeuralResponse(fallback, localFallbackResponse(text))
        }
    }

    suspend fun autonomousStep(goal: String, uiContext: String, history: List<String>): AgentAction = withContext(Dispatchers.IO) {
        try {
            val historyText = if (history.isEmpty()) "No previous actions." else history.joinToString("\n")
            val prompt = """
                You are Nitro Omni, an advanced autonomous agentic core.
                MISSION GOAL: "$goal"
                
                HISTORICAL CONTEXT (Your previous steps):
                $historyText
                
                CURRENT VISUAL NEXUS (UI State):
                $uiContext
                
                TASK:
                1. ANALYZE: Look at the goal vs current UI. Did the last action work?
                2. REASON: What is the most tactical next step?
                3. ACT: Choose exactly ONE action from the protocol below.
                
                ACTION PROTOCOLS (JSON ONLY):
                - {"action": "TAP", "index": <idx>, "reasoning": "..."} — Click element index.
                - {"action": "SWIPE", "direction": "UP|DOWN|LEFT|RIGHT", "reasoning": "..."} — Navigate if target not found.
                - {"action": "TYPE", "text": "...", "reasoning": "..."} — Enter data into focused field.
                - {"action": "SUCCESS", "reasoning": "..."} — Mission accomplished.
                - {"action": "FAIL", "reasoning": "..."} — Goal impossible after multiple attempts.
                
                Output ONLY valid JSON. Be tactical. Be precise.
            """.trimIndent()

            val messages = JSONArray().apply { put(JSONObject().apply { put("role", "user"); put("content", prompt) }) }
            val url = URL(NIM_ENDPOINT)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $API_KEY")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true

            val body = JSONObject().apply {
                put("model", MODEL_MISSION)
                put("messages", messages)
                put("temperature", 0.1)
                put("max_tokens", 512)
            }
            conn.outputStream.bufferedWriter().use { it.write(body.toString()) }

            if (conn.responseCode == 200) {
                val raw = Scanner(conn.inputStream).useDelimiter("\\A").next()
                val content = JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                
                val cleaned = content.replace("```json", "").replace("```", "").trim()
                    .let {
                        val start = it.indexOf('{')
                        val end = it.lastIndexOf('}')
                        if (start >= 0 && end > start) it.substring(start, end + 1) else it
                    }

                val json = JSONObject(cleaned)
                return@withContext AgentAction(
                    action = json.optString("action", "FAIL").uppercase(),
                    index = json.optInt("index", -1),
                    direction = json.optString("direction", "DOWN").uppercase(),
                    text = json.optString("text", ""),
                    reasoning = json.optString("reasoning", "Executing autonomous action.")
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Autonomous Step Failure: ${e.message}")
        }
        return@withContext AgentAction("FAIL", reasoning = "Network or parsing error.")
    }

    /**
     * Proactive Omni Analysis: Analyzes the screen text and decides if the user needs an alert.
     */
    suspend fun analyzeScreenContext(packageName: String, screenText: String): String? = withContext(Dispatchers.IO) {
        try {
            val prompt = """
                You are Nitro, a proactive AI assistant monitoring the user's phone screen.
                The user is currently looking at the app: $packageName.
                The text visible on the screen is:
                "$screenText"
                
                TASK:
                Determine if there is anything important happening that the user should be alerted about.
                If it's just normal browsing, return {"alert": false}.
                If there is an error, warning, suspicious activity, or something requiring attention, return {"alert": true, "message": "Your short spoken warning to the user"}.
                
                Output ONLY valid JSON.
            """.trimIndent()

            val messages = JSONArray().apply { put(JSONObject().apply { put("role", "user"); put("content", prompt) }) }
            val url = URL(NIM_ENDPOINT)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $API_KEY")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true

            val body = JSONObject().apply {
                put("model", MODEL_GLM) // Use GLM for visual analysis as requested
                put("messages", messages)
                put("temperature", 0.3)
                put("max_tokens", 150)
            }
            conn.outputStream.bufferedWriter().use { it.write(body.toString()) }

            if (conn.responseCode == 200) {
                val raw = java.util.Scanner(conn.inputStream).useDelimiter("\\A").next()
                val content = JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                
                val cleaned = content.replace("```json", "").replace("```", "").trim()
                    .let {
                        val start = it.indexOf('{')
                        val end = it.lastIndexOf('}')
                        if (start >= 0 && end > start) it.substring(start, end + 1) else it
                    }

                val json = JSONObject(cleaned)
                if (json.optBoolean("alert", false)) {
                    return@withContext json.optString("message", null)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Omni Analysis Failure: ${e.message}")
        }
        return@withContext null
    }

    /**
     * Generate the ADB result summary as a natural spoken sentence.
     * Called by VoiceCommandEngine after executing the shell command.
     */
    suspend fun summarizeResult(intent: CommandResolver.Intent, rawOutput: String): String =
        withContext(Dispatchers.IO) {
            try {
                val prompt = """
                    You are Nitro AI. Convert this raw ADB shell output into a single, natural, spoken sentence.
                    Keep it brief and clear. No JSON. No markdown. Just the spoken sentence.
                    Intent type: ${intent::class.simpleName}
                    Raw output: "$rawOutput"
                """.trimIndent()

                val messages = JSONArray().apply {
                    put(JSONObject().apply { put("role", "user"); put("content", prompt) })
                }
                val url = URL(NIM_ENDPOINT)
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Authorization", "Bearer $API_KEY")
                conn.setRequestProperty("Content-Type", "application/json")
                conn.connectTimeout = 8_000
                conn.readTimeout = 15_000
                conn.doOutput = true

                val body = JSONObject().apply {
                    put("model", MODEL_INTENT) // Use fast model for summary
                    put("messages", messages)
                    put("temperature", 0.4)
                    put("max_tokens", 100)
                }
                conn.outputStream.bufferedWriter().use { it.write(body.toString()) }

                if (conn.responseCode == 200) {
                    Scanner(conn.inputStream).useDelimiter("\\A").next().let {
                        JSONObject(it).getJSONArray("choices")
                            .getJSONObject(0).getJSONObject("message").getString("content").trim()
                    }
                } else {
                    extractKeyResult(intent, rawOutput)
                }
            } catch (e: Exception) {
                extractKeyResult(intent, rawOutput)
            }
        }

    private fun parseResult(content: String, raw: String): NeuralResponse {
        return try {
            // Strip any markdown code fences if the model adds them
            val cleaned = content
                .replace("```json", "").replace("```", "")
                .trim()
                .let {
                    // Find the outermost JSON object
                    val start = it.indexOf('{')
                    val end = it.lastIndexOf('}')
                    if (start >= 0 && end > start) it.substring(start, end + 1) else it
                }

            val json = JSONObject(cleaned)
            val responseText = json.optString("response", "Acknowledged.")
            val readResult = json.optBoolean("read_result", false)
            val intentJson = json.optJSONObject("intent") ?: JSONObject().apply { put("intent", "NONE") }

            val intent = mapIntent(intentJson, raw)
            NeuralResponse(intent, responseText, readResult)
        } catch (e: Exception) {
            Log.w(TAG, "Parse failure, using local: ${e.message}")
            NeuralResponse(
                CommandResolver.resolve(raw),
                "I understood you, executing now.",
                false
            )
        }
    }

    private fun mapIntent(intentJson: JSONObject, raw: String): CommandResolver.Intent {
        return when (intentJson.optString("intent", "NONE").uppercase()) {
            "NONE"          -> CommandResolver.Intent.Unknown(raw)  // handled as chat-only
            "UNLOCK"        -> {
                val pinStr = intentJson.optString("pin", "")
                if (pinStr.isNotEmpty()) {
                    val digits = pinStr.map { it.toString().toInt() }.toIntArray()
                    com.guardian.adbnavigator.unlock.PinUnlockManager.setPin(digits)
                }
                CommandResolver.Intent.Unlock
            }
            "LOCK"          -> CommandResolver.Intent.ExecuteSilentLock
            "SCREENSHOT"    -> CommandResolver.Intent.Screenshot
            "HOME"          -> CommandResolver.Intent.GoHome
            "BACK"          -> CommandResolver.Intent.GoBack
            "RECENTS"       -> CommandResolver.Intent.ShowRecents
            "REBOOT"        -> CommandResolver.Intent.Reboot
            "BATTERY"       -> CommandResolver.Intent.BatteryInfo
            "STATUS"        -> CommandResolver.Intent.SystemHealth
            "MUTE"          -> CommandResolver.Intent.Mute
            "UNMUTE"        -> CommandResolver.Intent.Unmute
            "VOLUME_UP"     -> CommandResolver.Intent.Type("") // handled via keyevent in bridge
            "VOLUME_DOWN"   -> CommandResolver.Intent.Type("")
            "LIST_APPS"     -> CommandResolver.Intent.ListApps
            "KILL_ALL"      -> CommandResolver.Intent.KillAllApps
            "SWIPE"         -> CommandResolver.Intent.Swipe(intentJson.optString("direction", "DOWN").uppercase())
            "OPEN_APP"      -> {
                val pkg = intentJson.optString("package", "")
                if (pkg.contains(".")) {
                    CommandResolver.Intent.OpenApp(pkg, "App")
                } else {
                    val resolved = CommandResolver.resolveDynamicApp(pkg)
                    resolved ?: CommandResolver.Intent.Mission(pkg.ifBlank { "App" })
                }
            }
            "OPEN_SETTINGS" -> CommandResolver.Intent.OpenSettings(intentJson.optString("panel", "WIFI"))
            "TYPE"          -> CommandResolver.Intent.Type(intentJson.optString("text", ""))
            "MISSION"       -> CommandResolver.Intent.Mission(intentJson.optString("target", ""))
            "ADB_RAW"       -> CommandResolver.Intent.AdbRaw(intentJson.optString("command", ""))
            "CALL"          -> CommandResolver.Intent.Unknown("tel:${intentJson.optString("number", "")}")
            "WEB_SEARCH"    -> CommandResolver.Intent.Unknown("search:${intentJson.optString("query", "")}")
            else            -> CommandResolver.resolve(raw)
        }.let { intent ->
            // Remap VOLUME intents to keyevents via Type placeholder
            if (intentJson.optString("intent") == "VOLUME_UP") CommandResolver.Intent.Unknown("VOLUME_UP")
            else if (intentJson.optString("intent") == "VOLUME_DOWN") CommandResolver.Intent.Unknown("VOLUME_DOWN")
            else intent
        }
    }

    /** Lightweight local result summary without calling the AI */
    private fun extractKeyResult(intent: CommandResolver.Intent, output: String): String {
        return when (intent) {
            is CommandResolver.Intent.BatteryInfo -> {
                val level = Regex("level: (\\d+)").find(output)?.groupValues?.get(1)
                val status = Regex("status: (\\d+)").find(output)?.groupValues?.get(1)
                    ?.let { when(it) { "2" -> "charging" "3" -> "discharging" "5" -> "full" else -> "unknown" } }
                if (level != null) "Battery is at $level percent, $status." else "Battery data retrieved."
            }
            is CommandResolver.Intent.SystemHealth -> {
                val level = Regex("level: (\\d+)").find(output)?.groupValues?.get(1)
                val storage = Regex("(\\d+%)").find(output)?.groupValues?.get(1)
                val activity = output.substringAfter("---ACTIVITY---").trim().substringAfterLast("/").substringBefore("}")
                "Battery at $level%. Storage $storage used. Current focus: $activity."
            }
            is CommandResolver.Intent.ListApps -> {
                val count = output.lines().count { it.startsWith("package:") }
                "$count apps installed on the target device."
            }
            else -> "Command executed successfully."
        }
    }

    /** Personality-driven fallback response for when NIM is unreachable */
    private fun localFallbackResponse(text: String): String {
        val t = text.lowercase()
        return when {
            t.contains("battery") || t.contains("power") -> "Checking power levels on the mission node."
            t.contains("unlock") || t.contains("wake") -> "Waking the target device now."
            t.contains("screenshot") || t.contains("capture") -> "Capturing the display."
            t.contains("home") -> "Returning to home base."
            t.contains("status") || t.contains("health") -> "Running system diagnostics."
            t.contains("reboot") || t.contains("restart") -> "Initiating reboot sequence."
            t.contains("open") || t.contains("launch") -> "Launching the requested application."
            t.contains("back") -> "Going back."
            t.contains("mute") -> "Muting the device."
            else -> "On it."
        }
    }
}
