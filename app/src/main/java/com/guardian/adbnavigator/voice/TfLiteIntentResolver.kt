// ============================================================
// voice/TfLiteIntentResolver.kt (Neural + Hybrid)
// ============================================================
package com.guardian.adbnavigator.voice

import android.content.Context
import org.tensorflow.lite.task.text.nlclassifier.NLClassifier

/**
 * Nitro AI: High-Performance On-Device Intent Resolver.
 * Uses a TFLite Neural Classifier with a Deep NLU Semantic Fallback.
 */
object TfLiteIntentResolver {

    private var classifier: NLClassifier? = null

    /** Load the TFLite model from assets (if present) */
    fun init(context: Context) {
        try {
            val modelPath = "nitro_intent.tflite"
            val assets = context.assets.list("") ?: emptyArray()
            
            if (modelPath in assets) {
                classifier = NLClassifier.createFromFileAndOptions(
                    context, modelPath, NLClassifier.NLClassifierOptions.builder().build()
                )
            }
        } catch (e: Exception) {
            // Neural Pulse Offline
        }
    }

    /** Resolve raw text using TFLite or Natural Language Fallback */
    fun resolve(text: String): CommandResolver.Intent {
        val t = text.lowercase()

        // 1. TFLite Neural Pulse (Classification)
        classifier?.let { model ->
            val results = model.classify(text)
            val top = results.maxByOrNull { it.score }
            if (top != null && top.score > 0.8) {
                return mapLabelToIntent(top.labeled, text)
            }
        }

        // 2. Hybrid Semantic Fallback (Deep NLU)
        return CommandResolver.resolve(t)
    }

    /** Maps a Neural label to a Structured Intent */
    private fun mapLabelToIntent(label: String, originalText: String): CommandResolver.Intent {
        return when (label) {
            "unlock"     -> CommandResolver.Intent.Unlock
            "battery"    -> CommandResolver.Intent.BatteryInfo
            "screenshot" -> CommandResolver.Intent.Screenshot
            "reboot"     -> CommandResolver.Intent.Reboot
            "mute"       -> CommandResolver.Intent.Mute
            "unmute"     -> CommandResolver.Intent.Unmute
            "home"       -> CommandResolver.Intent.GoHome
            "back"       -> CommandResolver.Intent.GoBack
            "recents"    -> CommandResolver.Intent.ShowRecents
            "wifi"       -> CommandResolver.Intent.OpenSettings("WIFI")
            "aod"        -> CommandResolver.Intent.OpenSettings("DISPLAY")
            else         -> CommandResolver.resolve(originalText)
        }
    }
}
