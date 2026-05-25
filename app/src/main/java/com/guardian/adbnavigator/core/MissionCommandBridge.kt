package com.guardian.adbnavigator.core

import com.guardian.adbnavigator.voice.CommandResolver
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * MISSION COMMAND BRIDGE: Execution layer + event bus.
 * Returns raw shell output so the AI can narrate results.
 */
object MissionCommandBridge {

    data class ExecutionResult(val success: Boolean, val rawOutput: String = "")

    enum class Command {
        TOGGLE_STEALTH,
        TRIGGER_SCAN,
        ENGAGE_MIRROR,
        TERMINATE_LINK,
        STATUS_NORMAL,
        STATUS_HEALING,
        STATUS_CRITICAL
    }

    private val _commands = MutableSharedFlow<Command>(extraBufferCapacity = 1)
    val commands: SharedFlow<Command> = _commands.asSharedFlow()

    suspend fun dispatch(command: Command) {
        _commands.emit(command)
    }

    /** Execute a mission intent and return success + raw output for AI narration */
    suspend fun execute(context: android.content.Context, intent: CommandResolver.Intent): ExecutionResult {
        Log.i("MissionBridge", "Executing: ${intent::class.simpleName}")

        return try {
            when (intent) {
                // ── Actions with no ADB output ──────────────────────────────
                is CommandResolver.Intent.ExecuteSilentLock -> {
                    NitroDeviceAdmin.executeSilentLock(context)
                    ExecutionResult(true)
                }
                is CommandResolver.Intent.OverrideMasterPin -> {
                    NitroDeviceAdmin.overrideDevicePin(context, "0000")
                    ExecutionResult(true)
                }

                // ── Volume keyevents ────────────────────────────────────────
                // ── Volume / Hardware ───────────────────────────────────────
                is CommandResolver.Intent.Mute -> shell("media volume --stream 3 --set 0")
                is CommandResolver.Intent.Unmute -> shell("media volume --stream 3 --set 7")
                is CommandResolver.Intent.VolumeUp -> shell("input keyevent 24")
                is CommandResolver.Intent.VolumeDown -> shell("input keyevent 25")
                is CommandResolver.Intent.TorchOn -> shell("cmd notification post -S bigtext -t 'Nitro' '1' 'Torch On'; cmd flashlight on")
                is CommandResolver.Intent.TorchOff -> shell("cmd flashlight off")
                is CommandResolver.Intent.WifiOn -> shell("cmd wifi set-scan-always-available enabled; svc wifi enable")
                is CommandResolver.Intent.WifiOff -> shell("svc wifi disable")
                is CommandResolver.Intent.BluetoothOn -> shell("cmd bluetooth_manager enable")
                is CommandResolver.Intent.BluetoothOff -> shell("cmd bluetooth_manager disable")


                // ── Navigation ──────────────────────────────────────────────
                is CommandResolver.Intent.Unlock -> {
                    com.guardian.adbnavigator.unlock.PinUnlockManager.unlock()
                    ExecutionResult(true)
                }
                is CommandResolver.Intent.GoHome      -> shell("input keyevent 3")
                is CommandResolver.Intent.GoBack      -> shell("input keyevent 4")
                is CommandResolver.Intent.ShowRecents -> shell("input keyevent 187")
                is CommandResolver.Intent.Reboot      -> shell("reboot")

                // ── Screen / Media ──────────────────────────────────────────
                is CommandResolver.Intent.Screenshot  -> shell("screencap -p /sdcard/nitro_snap.png")

                // ── Info commands (output will be read back) ─────────────────
                is CommandResolver.Intent.BatteryInfo  -> shell("dumpsys battery")
                is CommandResolver.Intent.SystemHealth -> shell("""
                    echo "---BATTERY---"; dumpsys battery | grep -E "level|status|health|temp";
                    echo "---STORAGE---"; df -h /data | tail -1;
                    echo "---RAM---"; free -m | grep "Mem";
                    echo "---UPTIME---"; uptime;
                    echo "---ACTIVITY---"; dumpsys activity activities | grep "mResumedActivity" | head -1
                """.trimIndent())
                is CommandResolver.Intent.ListApps     -> shell("pm list packages -3")

                // ── System tweaks ───────────────────────────────────────────
                is CommandResolver.Intent.KillAllApps -> shell("am kill-all")
                is CommandResolver.Intent.SetRefresh  -> shell("wm density ${intent.hz}")
                is CommandResolver.Intent.SetDPI      -> shell("wm density ${intent.dpi}")
                is CommandResolver.Intent.AirplaneModeOn  -> shell("settings put global airplane_mode_on 1; am broadcast -a android.intent.action.AIRPLANE_MODE")
                is CommandResolver.Intent.AirplaneModeOff -> shell("settings put global airplane_mode_on 0; am broadcast -a android.intent.action.AIRPLANE_MODE")

                // ── Apps ────────────────────────────────────────────────────
                is CommandResolver.Intent.OpenApp ->
                    shell("monkey -p ${intent.pkg} -c android.intent.category.LAUNCHER 1")

                is CommandResolver.Intent.OpenSettings -> {
                    val action = when (intent.panel.uppercase()) {
                        "WIFI"        -> "android.settings.WIFI_SETTINGS"
                        "BLUETOOTH"   -> "android.settings.BLUETOOTH_SETTINGS"
                        "DISPLAY"     -> "android.settings.DISPLAY_SETTINGS"
                        "SOUND"       -> "android.settings.SOUND_SETTINGS"
                        "APPS"        -> "android.settings.APPLICATION_SETTINGS"
                        "DEVELOPER"   -> "android.settings.APPLICATION_DEVELOPMENT_SETTINGS"
                        else          -> "android.settings.SETTINGS"
                    }
                    shell("am start -a $action")
                }

                // ── Input & Communication ───────────────────────────────────
                is CommandResolver.Intent.Type  -> shell("input text \"${intent.text.replace(" ", "%s")}\"")
                
                is CommandResolver.Intent.CallContact -> {
                    if (intent.number.isNotEmpty()) {
                        shell("am start -a android.intent.action.CALL -d tel:${intent.number}")
                    } else {
                        // Fallback: search for contact in dialer
                        shell("am start -a android.intent.action.VIEW -d tel:${intent.name}")
                    }
                }
                
                is CommandResolver.Intent.MessageContact -> {
                    val body = intent.text.replace(" ", "%s")
                    if (intent.number.isNotEmpty()) {
                        shell("am start -a android.intent.action.SENDTO -d sms:${intent.number} --es sms_body \"$body\"")
                    } else {
                        shell("am start -a android.intent.action.VIEW -d sms: --es address \"${intent.name}\" --es sms_body \"$body\"")
                    }
                }
                
                is CommandResolver.Intent.Unknown -> {
                    when (intent.raw) {
                        "VOLUME_UP"   -> shell("input keyevent 24")
                        "VOLUME_DOWN" -> shell("input keyevent 25")
                        else -> {
                            if (intent.raw.startsWith("tel:")) {
                                shell("am start -a android.intent.action.CALL -d ${intent.raw}")
                            } else if (intent.raw.startsWith("search:")) {
                                val query = intent.raw.substringAfter("search:").replace(" ", "%s")
                                shell("am start -a android.intent.action.VIEW -d \"https://www.google.com/search?q=$query\"")
                            } else {
                                ExecutionResult(false)
                            }
                        }
                    }
                }

                is CommandResolver.Intent.Swipe -> {
                    val res = when (intent.direction.uppercase()) {
                        "UP"    -> AdbConnectionManager.monkeySwipe(540, 1600, 540, 600, 400)
                        "DOWN"  -> AdbConnectionManager.monkeySwipe(540, 600, 540, 1600, 400)
                        "LEFT"  -> AdbConnectionManager.monkeySwipe(900, 900, 200, 900, 400)
                        "RIGHT" -> AdbConnectionManager.monkeySwipe(200, 900, 900, 900, 400)
                        else    -> TacticalResponse("Invalid Direction", isSuccess = false)
                    }
                    ExecutionResult(res.isSuccess, res.output ?: "")
                }

                is CommandResolver.Intent.Tap -> {
                    val res = AdbConnectionManager.monkeyTap(intent.x, intent.y)
                    ExecutionResult(res.isSuccess, res.output ?: "")
                }
                is CommandResolver.Intent.AdbRaw -> shell(intent.command)

                // ── Mission is handled by RalphLoopController upstream ──────
                is CommandResolver.Intent.Mission -> ExecutionResult(true)

                else -> ExecutionResult(false)
            }
        } catch (e: Exception) {
            Log.e("MissionBridge", "Execution Failure: ${e.message}")
            ExecutionResult(false)
        }
    }

    private suspend fun shell(cmd: String): ExecutionResult {
        val result = AdbConnectionManager.shell(cmd)
        return ExecutionResult(result.isSuccess, result.output)
    }
}
