// ============================================================
// voice/GeminiCommandResolver.kt
// ============================================================
package com.guardian.adbnavigator.voice

import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.google.ai.client.generativeai.type.generationConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Nitro AI Gemini Intent Resolver.
 * Uses Gemini 1.5 Flash to decode natural language into ADB intents.
 */
object GeminiCommandResolver {

    // IMPORTANT: Paste your Gemini API Key here or load it from build config
    private const val API_KEY = "PASTE_YOUR_GEMINI_API_KEY_HERE"

    private val model = GenerativeModel(
        modelName = "gemini-1.5-flash",
        apiKey = API_KEY,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
        },
        systemInstruction = content {
            text("""
                You are the Nitro AI ADB Assistant. Your goal is to parse user voice commands into structured ADB intents.
                Output ONLY valid JSON matching this schema:
                {
                   "intent": "Unlock" | "OpenApp" | "BatteryInfo" | "Screenshot" | "GoHome" | "GoBack" | "ShowRecents" | "Mute" | "Unmute" | "Reboot" | "Unknown",
                   "pkg": "string" (optional, for OpenApp),
                   "name": "string" (optional, for OpenApp)
                }

                Available Apps and Packages:
                - youtube: com.google.android.youtube
                - chrome: com.android.chrome
                - camera: com.sec.android.app.camera
                - whatsapp: com.whatsapp
                - settings: com.android.settings
                - gallery: com.sec.android.gallery3d
                - calculator: com.sec.android.app.popupcalculator
                - spotify: com.spotify.music
                - maps: com.google.android.apps.maps
                - instagram: com.instagram.android
                - messages: com.google.android.apps.messaging
                - phone: com.samsung.android.dialer
            """.trimIndent())
        }
    )

    /** Resolve raw text using Gemini 1.5 Flash */
    suspend fun resolve(text: String): CommandResolver.Intent {
        if (API_KEY == "PASTE_YOUR_GEMINI_API_KEY_HERE" || API_KEY.isBlank()) {
            // Fallback to manual resolver if no key
            return CommandResolver.resolve(text)
        }

        return try {
            val response = model.generateContent(text)
            val jsonStr = response.text ?: return CommandResolver.Intent.Unknown(text)
            
            val jsonObj = Json.parseToJsonElement(jsonStr).jsonObject
            val intentStr = jsonObj["intent"]?.jsonPrimitive?.content ?: "Unknown"

            when (intentStr) {
                "Unlock" -> CommandResolver.Intent.Unlock
                "BatteryInfo" -> CommandResolver.Intent.BatteryInfo
                "Screenshot" -> CommandResolver.Intent.Screenshot
                "GoHome" -> CommandResolver.Intent.GoHome
                "GoBack" -> CommandResolver.Intent.GoBack
                "ShowRecents" -> CommandResolver.Intent.ShowRecents
                "Mute" -> CommandResolver.Intent.Mute
                "Unmute" -> CommandResolver.Intent.Unmute
                "Reboot" -> CommandResolver.Intent.Reboot
                "OpenApp" -> {
                    val pkg = jsonObj["pkg"]?.jsonPrimitive?.content ?: ""
                    val name = jsonObj["name"]?.jsonPrimitive?.content ?: ""
                    if (pkg.isNotEmpty()) CommandResolver.Intent.OpenApp(pkg, name)
                    else CommandResolver.Intent.Unknown(text)
                }
                else -> CommandResolver.Intent.Unknown(text)
            }
        } catch (e: Exception) {
            // Fallback on error
            CommandResolver.resolve(text)
        }
    }
}
