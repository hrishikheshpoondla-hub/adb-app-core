// ============================================================
// apps/AppBrowserViewModel.kt
// ============================================================
package com.guardian.adbnavigator.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class DeviceApp(
    val packageName: String,
    val label: String,          // extracted from package name if no aapt
    val isSystem: Boolean = false
)

class AppBrowserViewModel : ViewModel() {

    private val _apps = MutableStateFlow<List<DeviceApp>>(emptyList())
    val apps: StateFlow<List<DeviceApp>> = _apps

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading

    val filteredApps get() = if (_query.value.isBlank()) _apps.value
        else _apps.value.filter {
            it.label.contains(_query.value, ignoreCase = true) ||
            it.packageName.contains(_query.value, ignoreCase = true)
        }

    // ── Load ────────────────────────────────────────────────

    fun loadApps(includeSystem: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            _loading.value = true
            try {
                // pm list packages returns "package:com.example.app"
                val flag = if (includeSystem) "" else "-3" // -3 = third-party only
                val raw = AdbConnectionManager.shell("pm list packages $flag")
                val packages = raw.lines()
                    .filter { it.startsWith("package:") }
                    .map { it.removePrefix("package:").trim() }

                _apps.value = packages.map { pkg ->
                    DeviceApp(
                        packageName = pkg,
                        label = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                        isSystem = !includeSystem
                    )
                }.sortedBy { it.label }
            } catch (e: Exception) {
                _apps.value = emptyList()
            } finally {
                _loading.value = false
            }
        }
    }

    // ── Launch ───────────────────────────────────────────────

    fun launchApp(pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            AdbConnectionManager.shell(
                "monkey -p $pkg -c android.intent.category.LAUNCHER 1"
            )
        }
    }

    fun forceStop(pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            AdbConnectionManager.shell("am force-stop $pkg")
        }
    }

    fun clearData(pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            AdbConnectionManager.shell("pm clear $pkg")
        }
    }

    fun uninstall(pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            AdbConnectionManager.shell("pm uninstall $pkg")
            loadApps()
        }
    }

    fun setQuery(q: String) { _query.value = q }
}
