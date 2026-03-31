// ============================================================
// voice/CommandResolver.kt (Full Natural Language)
// ============================================================
package com.guardian.adbnavigator.voice

import com.guardian.adbnavigator.core.AdbConnectionManager

/**
 * Nitro AI: High-Performance Natural Language Resolver.
 * Resolves conversational phrases into ADB system actions using semantic category mapping.
 */
object CommandResolver {

    sealed class Intent {
        object Unlock : Intent()
        object BatteryInfo : Intent()
        object Screenshot : Intent()
        object GoHome : Intent()
        object GoBack : Intent()
        object ShowRecents : Intent()
        object Mute : Intent()
        object Unmute : Intent()
        object Reboot : Intent()
        data class OpenApp(val pkg: String, val name: String) : Intent()
        data class OpenSettings(val panel: String) : Intent()
        data class Unknown(val raw: String) : Intent()
    }

    private val appTable = mutableMapOf<String, String>()

    /** Refresh the dynamic package cache from the Samsung target */
    suspend fun refreshAppCache() {
        try {
            val raw = AdbConnectionManager.shell("pm list packages")
            val packages = raw.lines()
                .filter { it.startsWith("package:") }
                .map { it.substringAfter("package:") }
            
            appTable.clear()
            packages.forEach { pkg ->
                val simpleName = pkg.substringAfterLast(".").lowercase()
                appTable[simpleName] = pkg
            }
            // Essential Overlays
            appTable["youtube"] = "com.google.android.youtube"
            appTable["chrome"] = "com.android.chrome"
            appTable["maps"] = "com.google.android.apps.maps"
            appTable["whatsapp"] = "com.whatsapp"
        } catch (e: Exception) {
            // Failed pulse
        }
    }

    /** The Natural Language Pulse: Decodes complex phrases into intents */
    fun resolve(text: String): Intent {
        val t = text.lowercase()

        // 1. Synonym Categories (Action-Based NLU)
        return when {
            // -- Identity & Access
            phrase(t, "unlock", "let me in", "entry", "bypass lock", "wake up") -> Intent.Unlock
            
            // -- System Vitals
            phrase(t, "battery", "juice level", "power", "energy", "how much battery") -> Intent.BatteryInfo
            phrase(t, "snapshot", "screenshot", "capture screen", "paparazzi") -> Intent.Screenshot
            phrase(t, "reboot", "restart", "cold start", "system refresh") -> Intent.Reboot
            
            // -- Volume & Silence
            phrase(t, "mute", "quiet", "silence", "shut up", "no sound") -> Intent.Mute
            phrase(t, "unmute", "sound on", "volume up", "noisy", "speak") -> Intent.Unmute
            
            // -- System Dashboards
            phrase(t, "wifi", "network", "internet", "signal", "connect") -> Intent.OpenSettings("WIFI")
            phrase(t, "aod", "clock", "always on display", "lock screen info") -> Intent.OpenSettings("DISPLAY")
            phrase(t, "knox", "secure", "safe", "vault", "protection", "security") -> Intent.OpenSettings("SECURITY_SETTINGS")
            
            // -- Navigation Mastery
            phrase(t, "home", "main menu", "center", "exit all") -> Intent.GoHome
            phrase(t, "back", "previous", "return", "go away") -> Intent.GoBack
            phrase(t, "recent", "switcher", "task manager", "overview") -> Intent.ShowRecents

            // -- Generic App Launch (Fuzzy Resolve)
            phrase(t, "open", "launch", "start", "run", "show me") -> {
                resolveDynamicApp(t) ?: Intent.Unknown(text)
            }

            // -- Implicit App Discovery (Direct Name)
            else -> resolveDynamicApp(t) ?: Intent.Unknown(text)
        }
    }

    /** Simple fuzzy matcher: detects if any app name is present in the phrase */
    private fun resolveDynamicApp(text: String): Intent? {
        val app = appTable.entries.firstOrNull { (name, _) -> name in text }
        return app?.let { Intent.OpenApp(it.value, it.key) }
    }

    /** Professional phrase matcher */
    private fun phrase(input: String, vararg options: String): Boolean {
        return options.any { input.contains(it) }
    }
}
