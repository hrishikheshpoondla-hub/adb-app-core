// ============================================================
// mirror/ScreenMirrorVideoDecoder.kt
// Definitive fix: Extract SPS/PPS (csd-0/csd-1) from Annex-B stream
// and inject into MediaFormat before configure(). This is the
// ONLY reliable way to avoid green screen on all Android OEMs.
// ============================================================
package com.guardian.adbnavigator.mirror

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import okio.BufferedSource
import java.nio.ByteBuffer

class ScreenMirrorVideoDecoder(
    private val source: BufferedSource,
    private val surface: Surface,
    private val width: Int = 1080,
    private val height: Int = 2400,
    private val onError: (String) -> Unit = {}
) {
    @Volatile private var isRunning = false
    private var decoder: MediaCodec? = null

    fun start() {
        isRunning = true
        Thread({ decodeLoop() }, "H264-Decoder").start()
    }

    fun stop() {
        isRunning = false
    }

    private fun decodeLoop() {
        var codec: MediaCodec? = null
        try {
            val buffer = ByteBuffer.allocate(256 * 1024) // 256KB buffer for smoother frame ingestion
            var sps: ByteArray? = null
            var pps: ByteArray? = null
            var syncStarted = false
            
            // Reusable NAL identification logic
            fun findStartCode(data: ByteBuffer, start: Int, end: Int): Int {
                for (i in start until end - 3) {
                    if (data.get(i) == 0.toByte() && data.get(i+1) == 0.toByte() && data.get(i+2) == 1.toByte()) return i
                    if (data.get(i) == 0.toByte() && data.get(i+1) == 0.toByte() && data.get(i+2) == 0.toByte() && data.get(i+3) == 1.toByte()) return i
                }
                return -1
            }

            val readBuf = ByteArray(32768) // 32KB buffer for faster ingestion
            while (isRunning) {
                // Log.d("H264Dec", "Awaiting stream data...")
                val n = try { source.read(readBuf) } catch (e: Exception) { 
                    Log.e("H264Dec", "Read error: ${e.message}")
                    break 
                }
                if (n <= 0) {
                    Log.w("H264Dec", "Stream closed (n=$n)")
                    break
                }
                Log.d("H264Dec", "Ingested $n bytes")
                
                // Guard against BufferOverflowException: compact if needed
                if (buffer.remaining() < n) {
                    buffer.compact()
                    if (buffer.remaining() < n) {
                        // Buffer truly full — skip this chunk to avoid crash
                        Log.w("H264Dec", "Buffer full, dropping $n bytes")
                        continue
                    }
                }
                buffer.put(readBuf, 0, n)
                buffer.flip()
                
                var pos = 0
                while (true) {
                    val remaining = buffer.limit() - pos
                    if (remaining < 5) break
                    
                    val start = findStartCode(buffer, pos, buffer.limit())
                    if (start == -1) {
                        pos = buffer.limit() - 4 // Leave enough for a possible partial start code
                        break
                    }
                    if (start > pos) { pos = start; continue }
                    
                    val end = findStartCode(buffer, start + 3, buffer.limit())
                    if (end == -1) break
                    
                    val nalSize = end - start
                    val nal = ByteArray(nalSize)
                    buffer.position(start)
                    buffer.get(nal)
                    
                    val headerSize = if (nal[3] == 1.toByte()) 4 else 3
                    val nalType = nal[headerSize].toInt() and 0x1F
                    
                    if (!syncStarted) {
                        when (nalType) {
                            7 -> { sps = nal; Log.i("H264Dec", "H-SYNC: SPS OK") }
                            8 -> { pps = nal; Log.i("H264Dec", "H-SYNC: PPS OK") }
                            5 -> {
                                if (sps != null && pps != null) {
                                    codec = initCodec(sps!!, pps!!)
                                    syncStarted = true
                                    feedNal(codec!!, nal)
                                }
                            }
                        }
                    } else if (codec != null) {
                        feedNal(codec!!, nal)
                        drainOutput(codec!!)
                    }
                    
                    pos = end
                }
                
                // Compact buffer for next read
                buffer.position(pos)
                buffer.compact()
            }
        } catch (e: Exception) {
            Log.e("H264Dec", "Decoder Fatal", e)
            onError(e.message ?: "CRASH")
        } finally {
            isRunning = false
            try { codec?.stop(); codec?.release() } catch (_: Exception) {}
        }
    }

    private fun initCodec(sps: ByteArray, pps: ByteArray): MediaCodec {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setByteBuffer("csd-0", ByteBuffer.wrap(sps))
            setByteBuffer("csd-1", ByteBuffer.wrap(pps))
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, width * height)
            setInteger(MediaFormat.KEY_PUSH_BLANK_BUFFERS_ON_STOP, 1)
            // EXTREME LOW LATENCY (BASELINE PROFILE)
            setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            setInteger(MediaFormat.KEY_PRIORITY, 0)
            setInteger(MediaFormat.KEY_OPERATING_RATE, 120) // Overclock decoder cycle
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, 1)
            }
        }
        val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, surface, null, 0)
        codec.start()
        return codec
    }

    private fun feedNal(codec: MediaCodec, nal: ByteArray) {
        val inIdx = codec.dequeueInputBuffer(1000L) // Ultra-fast timeout
        if (inIdx >= 0) {
            codec.getInputBuffer(inIdx)?.apply {
                clear()
                put(nal)
                codec.queueInputBuffer(inIdx, 0, nal.size, System.nanoTime() / 1000L, 0)
            }
        }
    }

    private fun drainOutput(codec: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var outIdx = codec.dequeueOutputBuffer(info, 0L)
        while (outIdx >= 0) {
            codec.releaseOutputBuffer(outIdx, true)
            outIdx = codec.dequeueOutputBuffer(info, 0L)
        }
    }
}
