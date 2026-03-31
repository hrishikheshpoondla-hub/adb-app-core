// ============================================================
// voice/VoiceCommandEngine.kt (Nitro Master Persona)
// ============================================================
package com.guardian.adbnavigator.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import com.guardian.adbnavigator.unlock.PinUnlockManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class VoiceCommandEngine(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext

    sealed class VoiceState {
        object Idle : VoiceState()
        object Listening : VoiceState()
        data class Heard(val text: String) : VoiceState()
        data class Speaking(val text: String) : VoiceState()
        data class Error(val msg: String) : VoiceState()
    }

    private val _voiceState = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val voiceState: StateFlow<VoiceState> = _voiceState

    private val _isContinuous = MutableStateFlow(false)
    val isContinuous: StateFlow<Boolean> = _isContinuous

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log

    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var ttsReady = false

    // ── Init ─────────────────────────────────────────────────

    fun init() {
        if (tts != null) return // already init
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                ttsReady = true
                speak("Nitro Master Online. Bridge pulse active.")
            }
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        TfLiteIntentResolver.init(context)
        viewModelScope.launch {
            CommandResolver.refreshAppCache()
        }
    }

    fun setContinuous(enabled: Boolean) {
        _isContinuous.value = enabled
    }

    fun destroy() {
        tts?.shutdown()
        recognizer?.destroy()
    }

    // ── Listen ───────────────────────────────────────────────

    fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {
                _voiceState.value = VoiceState.Listening
            }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull() ?: return
                _voiceState.value = VoiceState.Heard(text.lowercase())
                addLog("You: $text")
                handleCommand(text)
            }
            override fun onError(error: Int) {
                if (_isContinuous.value && error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    startListening()
                } else {
                    _voiceState.value = VoiceState.Error("Recognition error: $error")
                }
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })

        recognizer?.startListening(intent)
    }

    fun stopListening() {
        recognizer?.stopListening()
        _voiceState.value = VoiceState.Idle
    }

    // ── Connection Bridge ────────────────────────────────────

    private suspend fun ensureConnection(): Boolean {
        if (AdbConnectionManager.isConnected) return true
        addLog("System: Bridge lost. Attempting auto-hunt...")
        return false
    }

    // ── Command Dispatch (Nitro Persona) ─────────────────────

    private fun handleCommand(text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!ensureConnection()) {
                speak("Bridge Offline. Please re-engage primary link.")
                return@launch
            }

            val intent = TfLiteIntentResolver.resolve(text)
            when (intent) {
                is CommandResolver.Intent.Unlock -> {
                    speak("Access granted. Unlocking primary target.")
                    PinUnlockManager.unlock()
                }
                is CommandResolver.Intent.OpenApp -> {
                    speak("Engaging ${intent.name} package.")
                    AdbConnectionManager.shell("monkey -p ${intent.pkg} -c android.intent.category.LAUNCHER 1")
                }
                is CommandResolver.Intent.BatteryInfo -> {
                    val raw = AdbConnectionManager.shell("dumpsys battery | grep level")
                    val level = raw.trim().split(":").lastOrNull()?.trim() ?: "unknown"
                    speak("Target energy at $level percent. Systems stable.")
                }
                is CommandResolver.Intent.Screenshot -> {
                    speak("Capturing visual snapshot.")
                    AdbConnectionManager.shell("screencap -p /sdcard/nitro_shot.png")
                }
                is CommandResolver.Intent.GoHome -> {
                    speak("Returning to primary HUD.")
                    AdbConnectionManager.monkeyKey("3")
                }
                is CommandResolver.Intent.GoBack -> AdbConnectionManager.monkeyKey("4")
                is CommandResolver.Intent.ShowRecents -> AdbConnectionManager.monkeyKey("187")
                is CommandResolver.Intent.Mute -> {
                    AdbConnectionManager.shell("cmd media_session volume --set 0")
                    speak("Silence protocol engaged.")
                }
                is CommandResolver.Intent.Unmute -> {
                    AdbConnectionManager.shell("cmd media_session volume --set 10")
                    speak("Acoustics restored.")
                }
                is CommandResolver.Intent.OpenSettings -> {
                    speak("Deploying ${intent.panel} panel.")
                    val action = when (intent.panel) {
                        "WIFI" -> "android.settings.WIFI_SETTINGS"
                        "DISPLAY" -> "android.settings.DISPLAY_SETTINGS"
                        "SECURITY_SETTINGS" -> "android.settings.SECURITY_SETTINGS"
                        else -> "android.settings.SETTINGS"
                    }
                    AdbConnectionManager.shell("am start -a $action")
                }
                is CommandResolver.Intent.Reboot -> {
                    speak("System reboot initiated. Nitro Master entering standby.")
                    AdbConnectionManager.shell("reboot")
                }
                is CommandResolver.Intent.Unknown -> {
                    speak("Pulse recognized but intent is ambiguous. Please clarify command.")
                }
            }
        }
    }

    // ── TTS ──────────────────────────────────────────────────

    fun speak(text: String) {
        addLog("Master: $text")
        _voiceState.value = VoiceState.Speaking(text)
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nitro_id")
            viewModelScope.launch {
                delay(text.length * 50L + 800)
                if (_isContinuous.value) startListening()
                else _voiceState.value = VoiceState.Idle
            }
        } else {
            _voiceState.value = VoiceState.Idle
        }
    }

    private fun addLog(entry: String) {
        _log.value = (_log.value + entry).takeLast(50)
    }
}
