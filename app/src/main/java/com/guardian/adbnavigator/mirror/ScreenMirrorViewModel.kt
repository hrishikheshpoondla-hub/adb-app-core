// ============================================================
// mirror/ScreenMirrorViewModel.kt  (H.264 High-FPS Mode)
// ============================================================
package com.guardian.adbnavigator.mirror

import android.util.Log
import android.view.Surface
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class ScreenMirrorViewModel : ViewModel() {

    data class MirrorState(
        val isStreaming: Boolean = false,
        val error: String? = null
    )

    private val _state = MutableStateFlow(MirrorState())
    val state: StateFlow<MirrorState> = _state

    private var streamJob: Job? = null
    private var decoder: ScreenMirrorVideoDecoder? = null
    private var surface: Surface? = null
    private var deviceW = 1080
    private var deviceH = 2400

    fun setSurface(s: Surface?) { surface = s }

    fun startStream() {
        if (_state.value.isStreaming) return
        val s = surface ?: return
        streamJob = viewModelScope.launch(Dispatchers.IO) {
            _state.value = _state.value.copy(isStreaming = true, error = null)
            try {
                // Sizing Probe: Fetch actual hardware dimensions
                val sizeRaw = AdbConnectionManager.shell("wm size")
                sizeRaw.lines().firstOrNull { it.contains("Physical size:") }?.let { line ->
                    val dim = line.substringAfter(": ").split("x")
                    if (dim.size == 2) {
                        deviceW = dim[0].trim().toInt()
                        deviceH = dim[1].trim().toInt()
                        Log.i("MirrorVM", "Target Real Dimensions: ${deviceW}x${deviceH}")
                    }
                }
                
                while (isActive) {
                    // SAFE-MODE SCALE: 360x800 is a standard 720p-compatible half-scale.
                    val dw = 360; val dh = 800
                    Log.i("MirrorVM", "Engaging Safe-Mode Software Stream: ${dw}x${dh} @ 1.5M")
                    
                    AdbConnectionManager.openStream("shell,raw:screenrecord --size ${dw}x${dh} --bit-rate 1500000 --output-format=h264 --time-limit=1800 -").use { stream ->
                        decoder = ScreenMirrorVideoDecoder(stream.source, s, dw, dh) { err ->
                            Log.e("MirrorVM", "Stream error: $err")
                        }
                        decoder?.start()
                        while (isActive) delay(1000)
                    }
                    Log.w("MirrorVM", "Retrying...")
                    delay(1000)
                }
            } catch (e: Exception) {
                Log.e("MirrorVM", "Stream error", e)
                _state.value = _state.value.copy(error = e.message)
            } finally {
                decoder?.stop()
                decoder = null
                _state.value = _state.value.copy(isStreaming = false)
            }
        }
    }

    fun stopStream() {
        streamJob?.cancel()
        decoder?.stop()
        decoder = null
        _state.value = _state.value.copy(isStreaming = false)
    }

    // ── Touch / Input Forwarding ─────────────────────────────

    fun forwardTap(viewX: Float, viewY: Float, viewW: Int, viewH: Int) {
        val dx = (viewX / viewW * deviceW).toInt()
        val dy = (viewY / viewH * deviceH).toInt()
        viewModelScope.launch { AdbConnectionManager.monkeyTap(dx, dy) }
    }

    fun forwardSwipe(x1: Float, y1: Float, x2: Float, y2: Float, viewW: Int, viewH: Int) {
        fun mx(x: Float) = (x / viewW * deviceW).toInt()
        fun my(y: Float) = (y / viewH * deviceH).toInt()
        viewModelScope.launch {
            AdbConnectionManager.monkeySwipe(mx(x1), my(y1), mx(x2), my(y2), 50)
        }
    }

    fun forwardLongPress(viewX: Float, viewY: Float, viewW: Int, viewH: Int) {
        val dx = (viewX / viewW * deviceW).toInt()
        val dy = (viewY / viewH * deviceH).toInt()
        viewModelScope.launch {
            AdbConnectionManager.monkeySwipe(dx, dy, dx, dy, 1000)
        }
    }

    fun sendKeyEvent(keyCode: Int) {
        viewModelScope.launch(Dispatchers.IO) { 
            AdbConnectionManager.monkeyKey(keyCode.toString()) 
        }
    }

    fun unlock() {
        viewModelScope.launch(Dispatchers.IO) { 
            AdbConnectionManager.pinUnlock(intArrayOf(1, 3, 0, 9, 0, 6)) 
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopStream()
    }
}
