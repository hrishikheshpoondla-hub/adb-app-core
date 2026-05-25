// ============================================================
// files/FileBrowserViewModel.kt (Nitro Explorer Engine)
// ============================================================
package com.guardian.adbnavigator.files

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import android.util.Log
import android.os.Environment
import java.io.File

data class AdbFile(
    val name: String,
    val isDir: Boolean,
    val path: String,
    val size: String = "",
    val date: String = ""
)

data class FileState(
    val currentPath: String = "/sdcard",
    val files: List<AdbFile> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

class FileBrowserViewModel : ViewModel() {
    private val _state = MutableStateFlow(FileState())
    val state: StateFlow<FileState> = _state

    init {
        loadPath("/sdcard")
    }

    fun loadPath(path: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null, currentPath = path)
            try {
                // Using FastShell for instantaneous listing
                // ls -la format: drwxrwx--x 13 root root 4096 2024-03-27 12:00 Name
                val response = AdbConnectionManager.shell("ls -la '$path'")
                val parsed = parseLs(response.output, path)
                _state.value = _state.value.copy(files = parsed, isLoading = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message, isLoading = false)
            }
        }
    }

    fun navigateBack() {
        val current = _state.value.currentPath
        if (current == "/" || current == "") return
        val parent = current.substringBeforeLast("/", "").ifEmpty { "/" }
        loadPath(parent)
    }

    private fun parseLs(raw: String, basePath: String): List<AdbFile> {
        return raw.lines().mapNotNull { line ->
            if (line.startsWith("total")) return@mapNotNull null
            val parts = line.split(Regex("\\s+")).filter { part -> part.isNotEmpty() }
            if (parts.size < 7) return@mapNotNull null
            
            val isDir = parts[0].startsWith("d")
            // Name is everything after the date/time part (usually parts[6] or parts[7])
            // Standard Android 'ls -la' usually has name at index 7.
            // But let's find the first part that looks like a name.
            val name = parts.drop(7).joinToString(" ")
            if (name == "." || name == "..") return@mapNotNull null
            
            val path = if (basePath.endsWith("/")) "$basePath$name" else "$basePath/$name"
            AdbFile(
                name = name,
                isDir = isDir,
                path = path,
                size = if (isDir) "" else parts[3],
                date = "${parts[5]} ${parts[6]}"
            )
        }.sortedWith(compareBy({ f -> !f.isDir }, { f -> f.name.lowercase() }))
    }

    fun deleteFile(file: AdbFile) {
        viewModelScope.launch {
            try {
                val cmd = if (file.isDir) "rm -rf '${file.path}'" else "rm '${file.path}'"
                AdbConnectionManager.shell(cmd)
                loadPath(_state.value.currentPath)
            } catch (e: Exception) {
                Log.e("FileVM", "Delete failed", e)
            }
        }
    }

    fun downloadFile(file: AdbFile) {
        if (file.isDir) return // Basic impl: no recursive download yet
        viewModelScope.launch {
            try {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val localFile = File(downloadsDir, file.name)
                val success = AdbConnectionManager.pullFile(file.path, localFile)
                if (success) {
                    Log.i("FileVM", "Pulled ${file.name} to Downloads")
                } else {
                    _state.value = _state.value.copy(error = "Failed to pull ${file.name}")
                }
            } catch (e: Exception) {
                Log.e("FileVM", "Download failed", e)
                _state.value = _state.value.copy(error = "Download failed: ${e.message}")
            }
        }
    }
}
