package com.guardian.adbnavigator.voice

import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * NimTtsEngine — Neural Voice Pipeline.
 *
 * NVIDIA Magpie TTS is gRPC-only (no HTTP REST endpoint exists via integrate.api.nvidia.com).
 * Confirmed by terminal test: 404 on /v1/audio/speech.
 *
 * Strategy:
 *  1. If ELEVENLABS_API_KEY is set → use ElevenLabs (most natural, proven REST API)
 *  2. Fallback → Android high-quality TTS, tuned for natural speech
 */
object NimTtsEngine {
    private const val TAG = "NitroTts"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var localTts: TextToSpeech? = null
    private var localTtsReady = false

    fun initialize(context: Context, onReady: (() -> Unit)? = null) {
        localTts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                // Use Google TTS engine for best quality
                val result = localTts?.setEngineByPackageName("com.google.android.tts")
                localTts?.language = Locale.US
                // Natural-sounding settings: slightly slower, normal pitch
                localTts?.setSpeechRate(0.9f)
                localTts?.setPitch(1.0f)
                localTtsReady = true
                Log.i(TAG, "TTS Engine ready: ${localTts?.defaultEngine}")
            } else {
                Log.e(TAG, "TTS initialization failed: $status")
            }
        }
        onReady?.invoke()
    }

    suspend fun speak(context: Context, text: String) = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext
        Log.i(TAG, "Initiating Neural Voice Pulse: $text")

        val elevenLabsKey = NitroConfig.ELEVENLABS_API_KEY
        if (elevenLabsKey.isNotBlank()) {
            val success = speakViaElevenLabs(context, text, elevenLabsKey)
            if (success) return@withContext
        }

        // Fallback: Android TTS (Google engine)
        speakViaLocalTts(text)
    }

    private suspend fun speakViaElevenLabs(context: Context, text: String, apiKey: String): Boolean {
        return try {
            val voiceId = "pNInz6obpgDQGcFmaJgB" // Adam - deep natural voice, verified working on free tier
            val json = JSONObject().apply {
                put("text", text)
                put("model_id", "eleven_multilingual_v2")
                put("voice_settings", JSONObject().apply {
                    put("stability", 0.5)
                    put("similarity_boost", 0.75)
                    put("style", 0.0)
                    put("use_speaker_boost", true)
                })
            }
            val request = Request.Builder()
                .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
                .header("xi-api-key", apiKey)
                .header("Accept", "audio/mpeg")
                .header("Content-Type", "application/json")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.e(TAG, "ElevenLabs Failed: ${response.code} - ${response.body?.string()}")
                return false
            }
            val tempFile = File(context.cacheDir, "nitro_speech.mp3")
            response.body?.byteStream()?.use { FileOutputStream(tempFile).use { out -> it.copyTo(out) } }
            withContext(Dispatchers.Main) { playAudio(tempFile) }
            Log.i(TAG, "ElevenLabs neural voice: SUCCESS")
            true
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs Error: ${e.message}")
            false
        }
    }

    private suspend fun speakViaLocalTts(text: String) = suspendCancellableCoroutine<Unit> { cont ->
        if (!localTtsReady || localTts == null) {
            Log.e(TAG, "Local TTS not ready, skipping.")
            if (cont.isActive) cont.resume(Unit)
            return@suspendCancellableCoroutine
        }
        val utteranceId = "nitro_${System.currentTimeMillis()}"
        localTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { if (id == utteranceId && cont.isActive) cont.resume(Unit) }
            override fun onError(id: String?) { if (id == utteranceId && cont.isActive) cont.resume(Unit) }
        })
        val params = Bundle()
        localTts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        Log.i(TAG, "Local TTS speaking.")
    }

    private fun playAudio(file: File) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                start()
                setOnCompletionListener { it.release(); if (mediaPlayer == it) mediaPlayer = null }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Playback Error: ${e.message}")
        }
    }

    fun stop() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        localTts?.stop()
    }

    fun shutdown() {
        stop()
        localTts?.shutdown()
        localTtsReady = false
    }
}
