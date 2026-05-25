// ============================================================
// voice/CommandResolver.kt (Nitro Master NLU)
// ============================================================
package com.guardian.adbnavigator.voice

import com.guardian.adbnavigator.core.AdbConnectionManager
import android.util.Log

/**
 * Nitro AI: Nitro master control resolver.
 * Maps conversational instructions to high-privilege ADB system pulses.
 */
object CommandResolver {

    sealed class Intent {
        // --- Core ---
        object Unlock : Intent()
        object BatteryInfo : Intent()
        object Screenshot : Intent()
        object GoHome : Intent()
        object GoBack : Intent()
        object ShowRecents : Intent()
        object Mute : Intent()
        object Unmute : Intent()
        object Reboot : Intent()
        object ListApps : Intent()
        
        // --- Nitro Master Suite ---
        object SystemHealth : Intent()    // CPU, Temp, Memory
        object KillAllApps : Intent()      // Wipe background pulse
        object AirplaneModeOn : Intent()
        object AirplaneModeOff : Intent()
        // --- Media & Hardware ---
        object VolumeUp : Intent()
        object VolumeDown : Intent()
        object TorchOn : Intent()
        object TorchOff : Intent()
        object BluetoothOn : Intent()
        object BluetoothOff : Intent()
        object WifiOn : Intent()
        object WifiOff : Intent()
        
        // --- Comms ---
        data class CallContact(val name: String, val number: String = "") : Intent()
        data class MessageContact(val name: String, val text: String, val number: String = "") : Intent()

        // --- Missions ---
        data class SetDPI(val dpi: Int) : Intent()
        data class SetRefresh(val hz: Int) : Intent()
        data class OpenApp(val pkg: String, val name: String) : Intent()
        data class OpenSettings(val panel: String) : Intent()
        data class Mission(val target: String) : Intent()
        data class Type(val text: String) : Intent()
        data class Swipe(val direction: String) : Intent()
        data class Tap(val x: Int, val y: Int) : Intent()
        data class AdbRaw(val command: String) : Intent()
        data class Unknown(val raw: String) : Intent()
        object ExecuteSilentLock : Intent()
        object OverrideMasterPin : Intent()
    }

    private val contactCache = java.util.concurrent.ConcurrentHashMap<String, String>().apply {
        put("mom", "911") // Placeholder
        put("boss", "411")
    }

    private val appTable = java.util.concurrent.ConcurrentHashMap<String, String>().apply {
        put("youtube", "com.google.android.youtube")
        put("chrome", "com.android.chrome")
        put("maps", "com.google.android.apps.maps")
        put("whatsapp", "com.whatsapp")
    }

    suspend fun refreshAppCache() {
        try {
            val raw = AdbConnectionManager.shell("pm list packages").output
            val packages = raw.lines().filter { it.startsWith("package:") }.map { it.substringAfter("package:") }
            appTable.clear()
            packages.forEach { pkg ->
                appTable[pkg] = pkg // Store full package names
            }
            // Add a few common fallbacks just in case
            appTable["com.google.android.youtube"] = "com.google.android.youtube"
            appTable["com.whatsapp"] = "com.whatsapp"
        } catch (e: Exception) {
            Log.e("CommandResolver", "Failed to refresh app cache pulse: ${e.message}", e)
        }
    }

    /** 
     * Manually push a list of packages into the AI's neural app nexus.
     */
    fun updateAppCache(packages: List<String>) {
        appTable.clear()
        packages.forEach { pkg ->
            appTable[pkg] = pkg
        }
        // Fallbacks
        appTable["com.google.android.youtube"] = "com.google.android.youtube"
        appTable["com.whatsapp"] = "com.whatsapp"
        Log.i("CommandResolver", "AI App Nexus synchronized with ${appTable.size} pulses.")
    }

    fun resolve(text: String): Intent {
        val t = text.lowercase().trim()

        // 1. Nitro "Sir/Ma'am" Filter
        val clean = t.removePrefix("nitro").trim().removePrefix(",").trim()

        // 2. Dynamic Typing
        if (clean.startsWith("type ") || clean.startsWith("write ")) {
            val payload = text.trimStart().substringAfter(" ").trim()
            if (payload.isNotEmpty()) return Intent.Type(payload)
        }

        // 3. Nitro Master Pulses
        return when {
            // -- Health & Status --
            phrase(clean, "status", "health", "diagnostics", "system review") -> Intent.SystemHealth
            phrase(clean, "battery", "juice", "power level") -> Intent.BatteryInfo
            
            // -- System Control --
            phrase(clean, "list all apps", "list apps", "show apps") -> Intent.ListApps
            phrase(clean, "kill all", "clean memory", "wipe apps") -> Intent.KillAllApps
            phrase(clean, "airplane mode on", "go dark", "offline") -> Intent.AirplaneModeOn
            phrase(clean, "airplane mode off", "go live", "online") -> Intent.AirplaneModeOff
            
            // -- Display Hacks --
            phrase(clean, "high refresh", "smooth mode", "90hz", "120hz") -> Intent.SetRefresh(120)
            phrase(clean, "standard refresh", "60hz") -> Intent.SetRefresh(60)
            
            // -- Core Actions --
            phrase(clean, "unlock", "let me in", "entry", "wake up") -> Intent.Unlock
            phrase(clean, "snapshot", "screenshot", "capture") -> Intent.Screenshot
            phrase(clean, "reboot", "restart", "refresh system") -> Intent.Reboot
            phrase(clean, "mute", "silence", "shut up") -> Intent.Mute
            phrase(clean, "unmute", "sound on") -> Intent.Unmute
            phrase(clean, "volume up", "louder", "turn it up") -> Intent.VolumeUp
            phrase(clean, "volume down", "quieter", "turn it down") -> Intent.VolumeDown
            
            // -- Hardware Toggles --
            phrase(clean, "torch on", "flashlight on", "lumos") -> Intent.TorchOn
            phrase(clean, "torch off", "flashlight off", "nox") -> Intent.TorchOff
            phrase(clean, "wifi on", "enable wifi", "wifi enable") -> Intent.WifiOn
            phrase(clean, "wifi off", "disable wifi", "wifi disable") -> Intent.WifiOff
            phrase(clean, "bluetooth on", "enable bluetooth") -> Intent.BluetoothOn
            phrase(clean, "bluetooth off", "disable bluetooth") -> Intent.BluetoothOff

            // -- Comms --
            phrase(clean, "call ", "dial ") -> {
                val name = clean.replace("call ", "").replace("dial ", "").trim()
                Intent.CallContact(name, contactCache[name] ?: "")
            }
            phrase(clean, "message ", "text ", "send to ") -> {
                val parts = clean.replace("message ", "").replace("text ", "").replace("send to ", "").split(" saying ", " that says ", " ")
                val name = parts.getOrNull(0) ?: ""
                val textPayload = clean.substringAfter(name).trim().removePrefix("saying").removePrefix("that says").trim()
                Intent.MessageContact(name, textPayload, contactCache[name] ?: "")
            }

            // -- Navigation --
            phrase(clean, "home", "exit all", "main menu") -> Intent.GoHome
            phrase(clean, "back", "previous", "return") -> Intent.GoBack
            phrase(clean, "recent", "switcher", "tasks") -> Intent.ShowRecents
            
            // -- Settings Panels --
            phrase(clean, "wifi settings", "wifi panel") -> Intent.OpenSettings("wifi")
            phrase(clean, "display settings", "brightness settings") -> Intent.OpenSettings("display")
            phrase(clean, "battery settings", "power settings") -> Intent.OpenSettings("battery")
            phrase(clean, "bluetooth settings") -> Intent.OpenSettings("bluetooth")
            
            // -- Dynamic Discovery --
            phrase(clean, "open", "launch", "start", "run") -> resolveDynamicApp(clean) ?: Intent.Unknown(text)
            
            // -- Ghost Payloads (Nitro Admin) --
            phrase(clean, "lock target system", "execute silent lock", "lock device", "lock screen") -> Intent.ExecuteSilentLock
            phrase(clean, "initiate master override", "override master pin", "override pin", "hack pin") -> Intent.OverrideMasterPin

            // -- Dynamic Directional --
            // -- Autonomous Agent (Ralph Loop) --
            phrase(clean, "find and tap", "click on", "press the", "mission:") -> {
                val target = clean.replace("find and tap", "").replace("click on", "").replace("press the", "").replace("mission:", "").trim().removePrefix("on").trim()
                if (target.isNotEmpty()) Intent.Mission(target) else Intent.Unknown(text)
            }

            // -- Dynamic Directional --
            clean.contains("swipe") || clean.contains("scroll") -> {
                when {
                    phraseWord(clean, "up") -> Intent.Swipe("UP")
                    phraseWord(clean, "down") -> Intent.Swipe("DOWN")
                    phraseWord(clean, "left") -> Intent.Swipe("LEFT")
                    phraseWord(clean, "right") -> Intent.Swipe("RIGHT")
                    else -> Intent.Unknown(text)
                }
            }

            else -> resolveDynamicApp(clean) ?: Intent.Unknown(text)
        }
    }

    fun resolveDynamicApp(text: String): Intent? {
        val t = text.replace("open", "").replace("launch", "").replace("start", "").replace("run", "").trim().lowercase()
        if (t.isEmpty()) return null
        
        Log.i("CommandResolver", "Attempting to resolve dynamic app: $t")
        
        // Exact match
        var pkg = appTable.values.firstOrNull { it.equals(t, ignoreCase = true) }
        
        // Contains match (e.g. "flipkart" matches "com.flipkart.app")
        if (pkg == null) {
            pkg = appTable.values.firstOrNull { it.contains(t, ignoreCase = true) }
        }
        
        Log.i("CommandResolver", "Resolved package: $pkg")
        return pkg?.let { Intent.OpenApp(it, t) }
    }

    private fun phraseWord(input: String, option: String): Boolean {
        return "\\b$option\\b".toRegex().containsMatchIn(input)
    }

    private fun phrase(input: String, vararg options: String): Boolean {
        return options.any { input.contains(it) }
    }
}
