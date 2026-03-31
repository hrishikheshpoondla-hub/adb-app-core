// ============================================================
// antigravity/ai/AntiGravityAIViewModel.kt
// ============================================================
package com.guardian.adbnavigator.antigravity.ai

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AntiGravityAIViewModel(application: Application) : AndroidViewModel(application) {

    val ai = AntiGravityAI(application)

    // Expose AI state + history directly
    val aiState: StateFlow<AntiGravityAI.AIState> = ai.state
    val history: StateFlow<List<AntiGravityAI.ChatMessage>> = ai.history

    // Input text field state
    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText

    // Execution log (live step feedback)
    private val _executionLog = MutableStateFlow<List<String>>(emptyList())
    val executionLog: StateFlow<List<String>> = _executionLog

    init { ai.init() }

    fun onInputChange(text: String) { _inputText.value = text }

    // ── Submit a command ──────────────────────────────────────

    fun submit() {
        val text = _inputText.value.trim()
        if (text.isBlank()) return
        _inputText.value = ""
        _executionLog.value = emptyList()

        viewModelScope.launch {
            val plan = ai.instruct(text) ?: return@launch

            // Execute each step
            plan.steps.forEachIndexed { index, step ->
                ai.setExecuting(index + 1, plan.steps.size)
                logStep("▶ ${step.description}")

                try {
                    AdbConnectionManager.shell(step.command)
                    logStep("✓ ${step.description}")
                } catch (e: Exception) {
                    logStep("✗ ${step.description}: ${e.message}")
                }

                delay(step.delayAfterMs)
            }

            ai.setDone(plan.summary)
        }
    }

    // ── Quick fire (from gesture pad suggestions) ─────────────

    fun quickCommand(naturalLanguage: String) {
        _inputText.value = naturalLanguage
        submit()
    }

    // ── Helpers ───────────────────────────────────────────────

    private fun logStep(msg: String) {
        _executionLog.value = _executionLog.value + msg
    }

    fun clearHistory() {
        ai.clearHistory()
        _executionLog.value = emptyList()
    }

    override fun onCleared() {
        super.onCleared()
        ai.destroy()
    }
}
