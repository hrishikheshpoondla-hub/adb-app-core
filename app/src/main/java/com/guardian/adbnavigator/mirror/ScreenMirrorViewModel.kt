package com.guardian.adbnavigator.mirror

import android.util.Log
import android.view.Surface
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import com.guardian.adbnavigator.core.MissionCommandBridge
import com.guardian.adbnavigator.core.UiScout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScreenMirrorViewModel(application: Application) : AndroidViewModel(application) {

    private val _isMirroring = MutableStateFlow(false)
    val isMirroring: StateFlow<Boolean> = _isMirroring

    private val _isHudVisible = MutableStateFlow(true)
    val isHudVisible: StateFlow<Boolean> = _isHudVisible

    private val _uiNodes = MutableStateFlow<List<UiScout.UiElement>>(emptyList())
    val uiNodes: StateFlow<List<UiScout.UiElement>> = _uiNodes

    private val _batteryLevel = MutableStateFlow<Int?>(null)
    val batteryLevel: StateFlow<Int?> = _batteryLevel

    // Target Canvas Resolution Pulse
    var deviceWidth = 1080
    var deviceHeight = 2400

    @Volatile
    var surface: Surface? = null
    private var videoDecoder: ScreenMirrorVideoDecoder? = null

    private val _missionStatus = MutableStateFlow(MissionCommandBridge.Command.STATUS_NORMAL)
    val missionStatus: StateFlow<MissionCommandBridge.Command> = _missionStatus

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        viewModelScope.launch {
            MissionCommandBridge.commands.collectLatest { command ->
                when (command) {
                    MissionCommandBridge.Command.TOGGLE_STEALTH -> toggleHud()
                    MissionCommandBridge.Command.TRIGGER_SCAN -> captureLayout()
                    MissionCommandBridge.Command.ENGAGE_MIRROR -> startMirroring()
                    MissionCommandBridge.Command.TERMINATE_LINK -> stopMirroring()
                    else -> _missionStatus.value = command
                }
            }
        }
    }

    fun startMirroring() {
        if (surface == null) {
            Log.e("NitroMirror", "Cannot start without a registered Surface")
            return
        }

        // Start battery polling
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                if (_isMirroring.value) {
                    try {
                        val battStatus = AdbConnectionManager.getBatteryStatus()
                        val level = battStatus.lines().find { it.trim().startsWith("level:") }
                            ?.substringAfter("level:")?.trim()?.toIntOrNull()
                        _batteryLevel.value = level
                    } catch (e: Exception) {}
                }
                delay(30000)
            }
        }
        
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // TACTICAL RESOLUTION SYNC
                val size = AdbConnectionManager.getScreenSize()
                if (size != null) {
                    deviceWidth = size.first
                    deviceHeight = size.second
                    Log.i("NitroMirror", "Spatial Lock: ${deviceWidth}x${deviceHeight}")
                }

                _isMirroring.value = true
                
                // AGGRESSIVE TACTICAL REDUCTION: 
                // 480p scaling (0.45x) is the absolute sweet spot for 0-latency ADB mirroring.
                val scale = 0.45f
                val targetWidth = (deviceWidth * scale).toInt() / 16 * 16
                val targetHeight = (deviceHeight * scale).toInt() / 16 * 16
                val bitRate = 2500000 // 2.5 Mbps: Extreme stability, minimal network jitter.
                
                // Forcing --max-fps 60 and --max-size ensures the encoder doesn't over-buffer.
                val cmd = "exec:screenrecord --size ${targetWidth}x${targetHeight} --bit-rate $bitRate --max-fps 60 --time-limit 0 --output-format=h264 -"
                Log.d("NitroMirror", "Aggressive Pulse Engaged: $cmd")

                AdbConnectionManager.openStream(cmd).use { stream ->
                    videoDecoder = ScreenMirrorVideoDecoder(
                        source = stream.source,
                        surface = surface!!,
                        width = targetWidth,
                        height = targetHeight,
                        onError = { err ->
                            Log.e("NitroMirror", "Decoder error: $err")
                            _error.value = "Decoder Error: $err"
                        }
                    )
                    videoDecoder?.start()

                    while (_isMirroring.value && AdbConnectionManager.isConnected) {
                        delay(1000)
                    }
                    videoDecoder?.stop()
                }
            } catch (e: Exception) {
                Log.e("NitroMirror", "Persistent Stream Failure: ${e.message}")
                _error.value = "Stream Failure: ${e.message}"
            } finally {
                _isMirroring.value = false
            }
        }
    }

    fun stopMirroring() {
        _isMirroring.value = false
        videoDecoder?.stop()
    }

    fun captureLayout() {
        viewModelScope.launch {
            val xml = AdbConnectionManager.getUiDump()
            _uiNodes.value = UiScout.parseSimplifiedTree(xml)
            Log.i("NitroMirror", "UI Topology Scanned: ${_uiNodes.value.size} nodes.")
        }
    }

    fun injectKey(keyCode: String) {
        viewModelScope.launch { AdbConnectionManager.monkeyKey(keyCode) }
    }

    fun injectTap(x: Int, y: Int) {
        viewModelScope.launch { 
            Log.d("NitroMirror", "Injecting Tap at physical: ($x, $y)")
            AdbConnectionManager.monkeyTap(x, y) 
        }
    }

    fun injectSwipe(x1: Int, y1: Int, x2: Int, y2: Int) {
        viewModelScope.launch { 
            Log.d("NitroMirror", "Injecting Swipe at physical: ($x1, $y1) -> ($x2, $y2)")
            AdbConnectionManager.monkeySwipe(x1, y1, x2, y2) 
        }
    }

    fun toggleHud() {
        _isHudVisible.value = !_isHudVisible.value
    }

    fun togglePower() {
        viewModelScope.launch { AdbConnectionManager.togglePower() }
    }

    fun rotate(orientation: Int = 1) {
        viewModelScope.launch { AdbConnectionManager.rotate(orientation) }
    }

    // Expose screenshot path to UI
    private val _screenshotPath = MutableStateFlow<String?>(null)
    val screenshotPath: StateFlow<String?> = _screenshotPath

    fun takeScreenshot() {
        viewModelScope.launch {
            val app: android.app.Application = getApplication()
            val path = AdbConnectionManager.takeScreenshot(app.cacheDir)
            if (path.isNotEmpty()) {
                Log.i("NitroMirror", "Tactical Snapshot Captured: $path")
                _screenshotPath.value = path
            } else {
                _error.value = "Snapshot Failed"
            }
        }
    }

    fun clearScreenshot() {
        _screenshotPath.value = null
    }

    fun volumeUp() {
        viewModelScope.launch { AdbConnectionManager.volumeUp() }
    }

    fun volumeDown() {
        viewModelScope.launch { AdbConnectionManager.volumeDown() }
    }

    fun clearError() {
        _error.value = null
    }
}
