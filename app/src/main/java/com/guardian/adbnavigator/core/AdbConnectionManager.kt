// ============================================================
// core/AdbConnectionManager.kt
// ============================================================
package com.guardian.adbnavigator.core

import dadb.AdbKeyPair
import dadb.Dadb
import dadb.AdbStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import android.util.Log
import java.io.File

/**
 * Singleton that owns the live Dadb connection.
 * All ADB modules talk through this object.
 */
object AdbConnectionManager {

    sealed class State {
        object Disconnected : State()
        object Connecting : State()
        data class Connected(val host: String, val port: Int) : State()
        data class Error(val message: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.Disconnected)
    val state: StateFlow<State> = _state

    private var dadb: Dadb? = null
    private var persistentShell: AdbStream? = null
    private var monkeyStream: AdbStream? = null
    private var keyPair: AdbKeyPair? = null

    private fun ensurePersistentShell(): AdbStream {
        val d = requireConnected()
        if (persistentShell == null) {
            persistentShell = d.open("shell:")
        }
        return persistentShell!!
    }

    private suspend fun ensureMonkeyStream(): AdbStream = withContext(Dispatchers.IO) {
        val d = requireConnected()
        if (monkeyStream == null) {
            val isRunning = d.shell("pgrep monkey").allOutput.isNotBlank()
            if (!isRunning) {
                Log.i("AdbManager", "Igniting Monkey Interaction Server (Port 1080)...")
                d.open("shell:monkey --port 1080 --type network &") 
                delay(2000) // boot time
            }
            monkeyStream = d.open("tcp:1080")
        }
        monkeyStream!!
    }

    suspend fun monkeyTap(x: Int, y: Int) = withContext(Dispatchers.IO) {
        try {
            val s = ensureMonkeyStream()
            s.sink.writeUtf8("tap $x $y\n")
            s.sink.flush()
        } catch (e: Exception) {
            monkeyStream?.close(); monkeyStream = null
        }
    }

    suspend fun monkeySwipe(x1: Int, y1: Int, x2: Int, y2: Int, duration: Int) = withContext(Dispatchers.IO) {
        try {
            val s = ensureMonkeyStream()
            // Monkey 'drag' is faster than 'swipe'
            s.sink.writeUtf8("drag $x1 $y1 $x2 $y2 10\n")
            s.sink.flush()
        } catch (e: Exception) {
            monkeyStream?.close(); monkeyStream = null
        }
    }

    suspend fun monkeyKey(code: String) = withContext(Dispatchers.IO) {
        // Try Monkey Socket first for speed
        try {
            val s = ensureMonkeyStream()
            s.sink.writeUtf8("key down $code\nkey up $code\n")
            s.sink.flush()
        } catch (e: Exception) {
            monkeyStream?.close(); monkeyStream = null
            // FAILSAFE: Use the Persistent FastShell (Zero-Spawn)
            fastShell("input keyevent $code")
        }
    }

    suspend fun fastShell(cmd: String) = withContext(Dispatchers.IO) {
        try {
            val shell = ensurePersistentShell()
            shell.sink.writeUtf8("$cmd\n")
            shell.sink.flush()
        } catch (e: Exception) {
            Log.e("AdbManager", "FastShell failed, attempting re-pulse...", e)
            persistentShell?.close()
            persistentShell = null
            // Nitro Re-Pulse: If we are disconnected, try one re-connection
            reconnect()
        }
    }

    private suspend fun reconnect() {
        val currentState = _state.value
        if (currentState is State.Connected) {
            Log.i("AdbManager", "Neural Bridge Interrupted. Re-igniting Connection Pulse...")
            connect(currentState.host, currentState.port)
        }
    }

    /**
     * NITRO PIN UNLOCK: Ported from AdbPinUnlocker.java
     * Uses ultra-fast Monkey Sockets for instant injection.
     */
    suspend fun pinUnlock(pin: IntArray) = withContext(Dispatchers.IO) {
        try {
            Log.i("AdbManager", "Unlocking with PIN...")

            // 1. Wake the screen
            val d = requireConnected()
            d.shell("input keyevent 26")
            delay(500)

            // 2. Swipe up to reveal PIN pad
            d.shell("input swipe 540 1800 540 900 300")
            delay(800)

            // 3. Enter each digit once using keyevent
            // Keycode mapping: digit 0 = keycode 7, digit 1 = keycode 8, ..., digit 9 = keycode 16
            for (digit in pin) {
                val keyCode = digit + 7
                d.shell("input keyevent $keyCode")
                delay(100)
            }

            // 4. Confirm with Enter
            d.shell("input keyevent 66")
            Log.i("AdbManager", "PIN entry complete.")

        } catch (e: Exception) {
            Log.e("AdbManager", "PIN unlock failed: ${e.message}", e)
        }
    }

    fun initKeys(filesDir: File) {
        val privFile = File(filesDir, "adbkey")
        val pubFile = File(filesDir, "adbkey.pub")

        // 1. If NO UNIQUE IDENTITY EXISTS: Forge a new one.
        if (!privFile.exists()) {
            Log.i("AdbManager", "No identity found. Forging a New Nitro Identity...")
            KeyGenerationManager.forgeNewIdentity(filesDir)
        }

        // 2. LOAD IDENTITY: Prefer Local Unique Key, fallback to Heritage Hardcoded if corrupted.
        if (privFile.exists()) {
            Log.i("AdbManager", "Loading Unique Local Identity.")
            try {
                keyPair = AdbKeyPair.read(privFile, pubFile)
            } catch (e: Exception) {
                Log.e("AdbManager", "Identity corrupted, using internal fallback", e)
                keyPair = loadFallbackKeyPair(filesDir)
            }
        } else {
            // Last resort: standard heritage key
            Log.w("AdbManager", "Using Heritage Identity fallback.")
            keyPair = loadFallbackKeyPair(filesDir)
        }
    }

    private fun loadFallbackKeyPair(filesDir: File): AdbKeyPair {
        val privTmp = File(filesDir, "adbkey_fallback")
        val pubTmp  = File(filesDir, "adbkey_fallback.pub")
        privTmp.writeBytes(android.util.Base64.decode(PRIVATE_KEY_B64.trim(), android.util.Base64.DEFAULT))
        pubTmp.writeBytes(PUBLIC_KEY_B64.trim().toByteArray())
        return AdbKeyPair.read(privTmp, pubTmp)
    }

    suspend fun connect(host: String, port: Int = 5555): Boolean = withContext(Dispatchers.IO) {
        _state.value = State.Connecting
        Log.d("AdbManager", "Connecting to $host:$port...")
        try {
            dadb?.close()
            dadb = Dadb.create(host, port, keyPair)
            // Verify connection with a ping
            dadb!!.shell("echo ping")
            _state.value = State.Connected(host, port)
            Log.d("AdbManager", "Successfully connected to $host:$port")
            true
        } catch (e: Exception) {
            Log.e("AdbManager", "Connect failed: ${e.message}", e)
            _state.value = State.Error(e.message ?: "Connection failed")
            false
        }
    }

    fun disconnect() {
        dadb?.close()
        dadb = null
        _state.value = State.Disconnected
    }

    /** Run a shell command, return stdout as String */
    suspend fun shell(cmd: String): String = withContext(Dispatchers.IO) {
        Log.d("AdbManager", "shell: $cmd")
        val d = requireConnected()
        d.shell(cmd).allOutput
    }

    /** Run a shell command, stream raw stdout bytes */
    suspend fun shellBytes(cmd: String): ByteArray = withContext(Dispatchers.IO) {
        Log.d("AdbManager", "shellBytes (exec): $cmd")
        val d = requireConnected()
        d.open("exec:$cmd").use { stream ->
            stream.source.readByteArray()
        }
    }

    /** Open a raw ADB service stream for high-performance data */
    fun openStream(service: String): AdbStream {
        Log.d("AdbManager", "openStream: $service")
        return requireConnected().open(service)
    }

    /** Pull a file from device into a ByteArray */
    suspend fun pullFile(remotePath: String): ByteArray = withContext(Dispatchers.IO) {
        val d = requireConnected()
        val tmp = File.createTempFile("adb_pull_", ".tmp")
        d.pull(tmp, remotePath)
        tmp.readBytes().also { tmp.delete() }
    }

    /** Push a ByteArray to device path */
    suspend fun pushFile(data: ByteArray, remotePath: String) = withContext(Dispatchers.IO) {
        val d = requireConnected()
        val tmp = File.createTempFile("adb_push_", ".tmp")
        tmp.writeBytes(data)
        d.push(tmp, remotePath, 644, System.currentTimeMillis() / 1000)
        tmp.delete()
    }

    /** Push a local File to device */
    suspend fun pushFile(localFile: File, remotePath: String) = withContext(Dispatchers.IO) {
        val d = requireConnected()
        d.push(localFile, remotePath, 644, System.currentTimeMillis() / 1000)
    }

    private fun requireConnected(): Dadb =
        dadb ?: throw IllegalStateException("Not connected to any device")

    val isConnected get() = dadb != null && _state.value is State.Connected

    private val PRIVATE_KEY_B64 = """
        MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQC6ey143Thp+3Kw
        jdf6bUUwomR6WPanRP9pw7RlwsPNu0Bgc6PYDtS2Iu7pugj+lezutRAUoNjB6pze
        0RTHFwWDfYcETNrhyzNilQL+prHFIp2faAhOguuxU6zRjXTlJCtgzmP0Sd4PCm1/
        OgDm/T6EckgFcKc1YnIxlqsKTXWUG8B1RGLwhQ+Dg3JRSiWvUBeLmaVc55J+UbrN
        J0RLkXK1EZxk93IvhFMUqd+/eo53+sy0W5gLaGQfK8cqBlFD0fsBP52XMeYARKt9
        odk9nid0rrnfE43FEzYPOEPIsIuDPHI9SDTA5sFviDALueTCMv1gn6iAfBvrYo9I
        M6ClLQlhAgMBAAECggEAAIJqnJkBBCM0QQSyYdaewagLULOZsQAdt3YDi6mSiXDb
        Z2DZ5XK4OV5OSagY/MSPnCD700AAY/26U46NytCYJeyZYLbkYqLm6aW+pCMgxJ+J
        +Sv/WOl1+XMN6FJL2IsoVu350A2/KBdJkHdND+evB7nsWR702i7yDcrm0SSZzerC
        pcuUlDRbeqoum4RRSWPuqrfrqsIrHOkQ12Scc/Yc1eHVyKLPsdCKpP4vi00RdhIm
        436BiWlRnROZxcp0gYWNXnccjndJm6XIloCSrCdAAZQ21Xhcn6TqcXgTE7aT7dkM
        KggT4xvmwsCnfcvjuM8/L5VoqyFQi8pbyrxNOn7VAQKBgQDeLFffsawY5up12xnx
        B145je0lmYMxux4rsiHS/b5N/QyWBvKoXm//SWLs2EcB74ScO48YVE2hknh+9D4I
        Ay5Ja9D9qhzPJotRoftlRnz08ggEhNB52QWXg9XE+nPO82QHyOlG4+eX4j7jLqh0
        g7B/rNd81PDwb0tsH5as/WhSgQKBgQDW36nUEo8iTF2vsnmf1MwymjDaqUzKUSoD
        F0zMesEBqKMS9KmSmsg1pWDP7RBkdWz4jUDq2+XWRUIOOSN/mlD0EMAUAon27py4
        hImx91kFJGA7upsGCzQngwMzRcRsmHVBUnoIvvfOVqlp9dmX/uzhNprAWzohYQYF
        n1ZHQM2G4QKBgHyYH5uaVyoL7ba0beLmv+fE+RZZ9eIgzrWwixl5JY00+Sb1tIXJ
        mENxU2IBlCi4uwSmvgPl2zdeHecMb/EsX3vbU/O9v7RIKF9aWNKd6huv0+E83nFG
        zMUAsRRrZCDOC+31tSUFUG6z+ZKMKvpUk9m2A47FGG2t7H0xZd2TqzqBAoGBAM0n
        BxLAFYD9wIU7tfvwRHYb2YEsG3EfRSlmWaDxos1eoTQ7/JtIxNbTazeadAg2RTCa
        TNzvzuVhgsvpqgbu41PjmkCAnBDziRZzFLSiIJBURr1AUTrX/5ep8qhFeGDmvyz6
        /iDTk+2huGa+oF4Ku0fbxqzZbQrpg8JiexHUwWaBAoGASieoz1KMeTUA7YM+V630
        /ayhdKf73g19cxKbFbg8Suv090f2xt4bBJovnlV0ygLmu/d84rtKAJC8fhT80boo
        CNJ11c/1GRY1upFr6JbQwOpp4aMgoAoQx9VNiUKN8qkYU4drw1gl8XR1zuqdM0B/
        Qu3OHXJMn27GPhsAwPRrC8w=
    """.trimIndent()

    private const val PUBLIC_KEY_B64 = "QAAAAF+l/r9hCS2loDNIj2LrG3yAqJ9g/TLC5LkLMIhvwebANEg9cjyDi7DIQzgPNhPFjRPfua50J549fsGCyc8Aj5vB1itwS23Df0svXekESXD1NCdj4uiIuhGz+kSEIZBcrawEAAQA= hrish@DELLXPS15"
}
