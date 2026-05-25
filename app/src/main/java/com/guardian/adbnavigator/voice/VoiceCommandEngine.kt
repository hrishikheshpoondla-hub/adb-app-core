package com.guardian.adbnavigator.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.speech.tts.TextToSpeech
import java.util.Locale
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import com.guardian.adbnavigator.core.MissionCommandBridge
import com.guardian.adbnavigator.core.RalphLoopController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class VoiceCommandEngine : ViewModel() {

    sealed class VoiceState {
        object Idle : VoiceState()
        object Listening : VoiceState()
        object Heard : VoiceState()
        data class Speaking(val text: String) : VoiceState()
        data class Error(val msg: String) : VoiceState()
        data class Mission(val status: String) : VoiceState()
        object SelfHealing : VoiceState()
    }

    data class MissionEvent(val command: String, val result: String, val wasSuccessful: Boolean)

    private val _voiceState = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val voiceState: StateFlow<VoiceState> = _voiceState

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log

    private val _isContinuous = MutableStateFlow(false)
    val isContinuous: StateFlow<Boolean> = _isContinuous

    private val missionHistory = mutableListOf<MissionEvent>()
    private val RECOVERY_LIMIT = 2


    private var speechRecognizer: SpeechRecognizer? = null
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        NimTtsEngine.initialize(context)
        addLog("Nitro Master Pulse: Standby.")
        NimIntentResolver.resetMemory()
        
        // Observe Ralph (Autonomous Agent) State
        viewModelScope.launch {
            RalphLoopController.state.collect { rState ->
                when (rState) {
                    is RalphLoopController.RalphState.Reasoning -> {
                        _voiceState.value = VoiceState.Mission("Reasoning: ${rState.goal}")
                        addLog("RALPH_REASON: ${rState.goal}")
                    }
                    is RalphLoopController.RalphState.Acting -> {
                        _voiceState.value = VoiceState.Mission(rState.step)
                        addLog("RALPH_ACT: ${rState.step}")
                    }
                    is RalphLoopController.RalphState.Learning -> {
                        addLog("RALPH_LEARN: ${rState.result}")
                    }
                    is RalphLoopController.RalphState.Success -> {
                        _voiceState.value = VoiceState.Idle
                        addLog("MISSION_SUCCESS: ${rState.msg}")
                        respond("Mission successful. ${rState.msg}")
                    }
                    is RalphLoopController.RalphState.Halt -> {
                        _voiceState.value = VoiceState.Error(rState.error)
                        addLog("MISSION_HALT: ${rState.error}")
                        respond("Mission halted. ${rState.error}")
                    }
                    else -> {}
                }
            }
        }
        
        viewModelScope.launch {
            CommandResolver.refreshAppCache()
        }
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { addLog("Nitro: Listening... Pulse detected.") }
                override fun onBeginningOfSpeech() { _voiceState.value = VoiceState.Listening }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { _voiceState.value = VoiceState.Heard }
                override fun onError(error: Int) {
                    when(error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            if (_isContinuous.value) {
                                appContext?.let { startListening(it) }
                            }
                            return
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> return
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            _voiceState.value = VoiceState.Error("Network Hub Offline.")
                            addLog("Nitro: Network Hub Offline.")
                        }
                        else -> {
                            val msg = "Handshake Interrupted (Error $error)."
                            _voiceState.value = VoiceState.Error(msg)
                            addLog("Nitro: $msg")
                        }
                    }

                    if (_isContinuous.value) {
                        viewModelScope.launch {
                            kotlinx.coroutines.delay(1000)
                            appContext?.let { startListening(it) }
                        }
                    }
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    matches?.get(0)?.let { onCommandHeard(it) }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    fun startListening(context: Context) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        _voiceState.value = VoiceState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        speechRecognizer?.destroy()
        NimTtsEngine.shutdown()
    }

    fun onCommandHeard(text: String) {
        viewModelScope.launch {
            _voiceState.value = VoiceState.Heard
            addLog("You: $text")
            executeMasterPulse(text)
        }
    }

    private suspend fun executeMasterPulse(text: String, recoveryDepth: Int = 0) {
        if (!AdbConnectionManager.isConnected) {
            respond("The bridge is offline. Please establish the connection first.")
            return
        }

        try {
            _voiceState.value = VoiceState.Mission("Thinking...")
            
            // 1. TACTICAL LOCAL BYPASS (Instant Pulse)
            // If the local resolver identifies a high-priority command, skip the cloud.
            val localIntent = CommandResolver.resolve(text)
            val intent = if (localIntent !is CommandResolver.Intent.Unknown) {
                Log.i("VoiceCommandEngine", "Local Bypass Success: ${localIntent::class.simpleName}")
                addLog("LOCAL_BYPASS_ENGAGED")
                // Quick natural confirmation for local bypass
                val confirmation = when(localIntent) {
                    is CommandResolver.Intent.VolumeUp -> "Increasing volume."
                    is CommandResolver.Intent.VolumeDown -> "Decreasing volume."
                    is CommandResolver.Intent.TorchOn -> "Activating tactical light."
                    is CommandResolver.Intent.TorchOff -> "Deactivating light."
                    is CommandResolver.Intent.Unlock -> "Decrypting device link."
                    is CommandResolver.Intent.GoHome -> "Returning to base."
                    else -> "Executing ${localIntent::class.simpleName?.replace("Go", "")} pulse."
                }
                viewModelScope.launch { respond(confirmation) }
                localIntent
            } else {
                // 2. NEURAL CLOUD RESOLUTION (LLaMA 405B)
                val neural = NimIntentResolver.resolve(text)
                // Speak the response in a parallel coroutine to avoid blocking execution
                viewModelScope.launch { respond(neural.naturalResponse) }
                neural.intent
            }
            
            Log.i("VoiceCommandEngine", "Final Intent: ${intent::class.simpleName}")
            
            // Tactical Telemetry Log
            addLog("NEURAL_INTENT: ${intent::class.simpleName?.uppercase()}")
            
            // Always speak the natural response first
            // (Neural response already handled in parallel coroutine above)

            // If NIM returned NONE (chat-only), we're done — no ADB action needed
            if (intent is CommandResolver.Intent.Unknown && 
                intent.raw != "VOLUME_UP" && intent.raw != "VOLUME_DOWN") {
                _voiceState.value = VoiceState.Idle
                return
            }

            // Autonomous UI mission — delegate to Ralph Loop
            if (intent is CommandResolver.Intent.Mission) {
                Log.i("VoiceCommandEngine", "MISSION: Ralph Loop -> ${intent.target}")
                RalphLoopController.engage(intent.target)
                return
            }

            // Execute the intent and get the raw output
            val result = MissionCommandBridge.execute(appContext!!, intent)
            if (!result.success) {
                initiateRecovery(text, "Command failed in Bridge Execution layer", recoveryDepth)
            } else {
                MissionCommandBridge.dispatch(MissionCommandBridge.Command.STATUS_NORMAL)
                addToHistory(text, "Success", true)

                // If result needs reading (and wasn't handled by local bypass)
                if (intent !is CommandResolver.Intent.Unknown) {
                    // For local intents, we might want a simple confirmation if not already spoken
                    if (intent !is CommandResolver.Intent.Mission) {
                         // Some local intents might need a quick "Done" pulse
                    }
                }
                
                _voiceState.value = VoiceState.Idle
            }
            
        } catch (e: Exception) {
            Log.e("VoiceCommandEngine", "Mission Pulse Failure: ${e.message}")
            initiateRecovery(text, e.message ?: "Unknown internal failure", recoveryDepth)
        } finally {
            if (recoveryDepth == 0) {
                kotlinx.coroutines.delay(2500)
                if (_isContinuous.value) {
                    appContext?.let { startListening(it) }
                }
            }
        }
    }

    private suspend fun initiateRecovery(originalText: String, errorDetail: String, depth: Int) {
        if (depth >= RECOVERY_LIMIT) {
            MissionCommandBridge.dispatch(MissionCommandBridge.Command.STATUS_CRITICAL)
            respond("Mission reached critical failure depth. Sir/Ma'am.")
            _voiceState.value = VoiceState.Error("Critical Failure")
            return
        }

        addLog("Mission: Initiating Self-Healing Loop ($depth)...")
        _voiceState.value = VoiceState.SelfHealing
        MissionCommandBridge.dispatch(MissionCommandBridge.Command.STATUS_HEALING)

        respond("Mission Blocked: $errorDetail. No pivot available.")
        _voiceState.value = VoiceState.Idle
    }

    private fun addToHistory(cmd: String, res: String, success: Boolean) {
        missionHistory.add(MissionEvent(cmd, res, success))
        if (missionHistory.size > 20) missionHistory.removeAt(0)
    }

    private fun respond(msg: String) {
        val cleanedMsg = if (msg.contains("Nitro:")) msg.substringAfter("Nitro:").trim() else msg.trim()
        _voiceState.value = VoiceState.Speaking(cleanedMsg)
        // Dialogue reflection removed per USER request. Only Talkback (TTS) is active.
        
        viewModelScope.launch {
            appContext?.let { NimTtsEngine.speak(it, cleanedMsg) }
        }
    }

    private fun addLog(msg: String) {
        val currentList = _log.value.toMutableList()
        if (currentList.size >= 50) currentList.removeAt(0)
        currentList.add(msg)
        _log.value = currentList
    }

    fun setContinuous(enabled: Boolean) {
        _isContinuous.value = enabled
        if (enabled && _voiceState.value !is VoiceState.Listening) {
            appContext?.let { startListening(it) }
        } else if (!enabled) {
            stopListening()
        }
    }
}
