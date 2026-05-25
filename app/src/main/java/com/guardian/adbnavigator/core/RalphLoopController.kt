// ============================================================
// core/RalphLoopController.kt (Autonomous Agent Nexus)
// ============================================================
package com.guardian.adbnavigator.core

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * RalphLoopController - The "Brain" of the Full Potential Pulse.
 * Handles autonomous multi-step missions using recursion and verification.
 */
object RalphLoopController {

    sealed class RalphState {
        object Idle : RalphState()
        data class Reasoning(val goal: String) : RalphState()
        data class Acting(val step: String) : RalphState()
        data class Learning(val result: String) : RalphState()
        data class Success(val msg: String) : RalphState()
        data class Halt(val error: String) : RalphState()
    }

    private val _state = MutableStateFlow<RalphState>(RalphState.Idle)
    val state: StateFlow<RalphState> = _state.asStateFlow()

    /** 
     * THE HACK: Recursive Ralph Loop Engagement Pulse
     * Goal-Oriented Mission: Find and click elements autonomously.
     */
    suspend fun engage(targetText: String) = executeGoal(targetText)

    suspend fun executeGoal(targetText: String, maxSteps: Int = 20) = withContext(Dispatchers.IO) {
        _state.value = RalphState.Reasoning("Mission: $targetText")
        Log.i("Ralph", "Engaging Full Scale Agentic Loop for Goal: $targetText")
        val stepHistory = mutableListOf<String>()

        for (step in 1..maxSteps) {
            _state.value = RalphState.Acting("Step $step: Scanning nexus...")
            
            // PERCEIVE: Get context (Target-Aware Perception)
            try {
                val conn = AdbConnectionManager.state.value
                val isRemote = conn is AdbConnectionManager.State.Connected && conn.host != "127.0.0.1"

                val elements = if (isRemote) {
                    Log.i("Ralph", "Remote Target Locked. Using ADB UI Dump for perception.")
                    AdbConnectionManager.shell("uiautomator dump /sdcard/view.xml")
                    val response = AdbConnectionManager.shell("cat /sdcard/view.xml")
                    UiScout.parseSimplifiedTree(response.output)
                } else if (NitroAccessibilityService.lastElements.isNotEmpty()) {
                    Log.i("Ralph", "Self-Link Active. Using OMNI Instant Perception.")
                    NitroAccessibilityService.lastElements
                } else {
                    Log.i("Ralph", "OMNI Cache empty, falling back to ADB dump.")
                    AdbConnectionManager.shell("uiautomator dump /sdcard/view.xml")
                    val response = AdbConnectionManager.shell("cat /sdcard/view.xml")
                    UiScout.parseSimplifiedTree(response.output)
                }

                if (elements.isEmpty()) {
                    _state.value = RalphState.Learning("Nexus Empty. Retrying...")
                    delay(500)
                    continue
                }

                val uiContext = UiScout.buildUiContextString(elements)

                // REASON: Let NIM decide the next action with knowledge of history
                _state.value = RalphState.Reasoning("Agentic Reasoning...")
                val agentAction = com.guardian.adbnavigator.voice.NimIntentResolver.autonomousStep(targetText, uiContext, stepHistory)
                
                // Learn from this step: Add to history for next reflection
                stepHistory.add("Step $step: Tried ${agentAction.action} (Reasoning: ${agentAction.reasoning})")
                
                Log.i("Ralph", "Agent Decided: ${agentAction.action} - ${agentAction.reasoning}")
                _state.value = RalphState.Acting(agentAction.reasoning)

                // ACT: Execute the agent's decision
                when (agentAction.action) {
                    "SUCCESS" -> {
                        _state.value = RalphState.Success("Goal established: $targetText. ${agentAction.reasoning}")
                        return@withContext
                    }
                    "FAIL" -> {
                        _state.value = RalphState.Halt("Agent aborted: ${agentAction.reasoning}")
                        return@withContext
                    }
                    "TAP" -> {
                        val el = elements.find { it.index == agentAction.index }
                        if (el != null) {
                            AdbConnectionManager.monkeyTap(el.centerX, el.centerY)
                        } else {
                            Log.w("Ralph", "Agent returned invalid index: ${agentAction.index}")
                        }
                    }
                    "SWIPE" -> {
                        when (agentAction.direction) {
                            "UP"    -> AdbConnectionManager.monkeySwipe(540, 1600, 540, 600, 400)
                            "DOWN"  -> AdbConnectionManager.monkeySwipe(540, 600, 540, 1600, 400)
                            "LEFT"  -> AdbConnectionManager.monkeySwipe(900, 900, 200, 900, 400)
                            "RIGHT" -> AdbConnectionManager.monkeySwipe(200, 900, 900, 900, 400)
                            else    -> AdbConnectionManager.monkeySwipe(540, 600, 540, 1600, 400)
                        }
                    }
                    "TYPE" -> {
                        AdbConnectionManager.shell("input text \"${agentAction.text.replace(" ", "%s")}\"")
                        delay(500)
                        AdbConnectionManager.shell("input keyevent 66") // Enter
                    }
                }
                
                delay(300) // Verification Pause (Aggressive Pulse)
                
            } catch (e: Exception) {
                Log.e("Ralph", "Nexus Corruption: ${e.message}")
                _state.value = RalphState.Halt("Critical Nexus Failure: ${e.message}")
                return@withContext
            }
        }
        
        _state.value = RalphState.Halt("Max Steps ($maxSteps) reached without established Goal.")
    }
}
