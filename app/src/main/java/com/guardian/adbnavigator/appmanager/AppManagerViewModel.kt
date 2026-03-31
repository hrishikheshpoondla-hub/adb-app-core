package com.guardian.adbnavigator.appmanager

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class AppInfo(
    val packageName: String,
    val name: String = "",
    val isSystemApp: Boolean = false,
    val isEnabled: Boolean = true
)

class AppManagerViewModel : ViewModel() {

    data class AppManagerState(
        val apps: List<AppInfo> = emptyList(),
        val isLoading: Boolean = false,
        val searchQuery: String = "",
        val error: String? = null
    )

    private val _state = MutableStateFlow(AppManagerState())
    val state: StateFlow<AppManagerState> = _state

    fun loadApps() {
        if (_state.value.isLoading) return
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            try {
                val rawPackages = AdbConnectionManager.shell("pm list packages -f -u")
                val appList = rawPackages.lines()
                    .filter { it.startsWith("package:") }
                    .map { line ->
                        // Format: package:/path/to/base.apk=com.example.app
                        val pkg = line.substringAfterLast("=")
                        AppInfo(packageName = pkg, name = pkg.substringAfterLast("."))
                    }
                    .sortedBy { it.packageName }
                
                _state.value = _state.value.copy(apps = appList, isLoading = false)
            } catch (e: Exception) {
                Log.e("AppManager", "Load failed", e)
                _state.value = _state.value.copy(error = e.message, isLoading = false)
            }
        }
    }

    fun forceStop(packageName: String) {
        viewModelScope.launch {
            AdbConnectionManager.shell("am force-stop $packageName")
            // Optionally show a "Success" snackbar/message
            Log.i("AppManager", "Force-stopped: $packageName")
        }
    }

    fun disableApp(packageName: String) {
        viewModelScope.launch {
            AdbConnectionManager.shell("pm disable-user --user 0 $packageName")
            loadApps() // refresh state
        }
    }

    fun enableApp(packageName: String) {
        viewModelScope.launch {
            AdbConnectionManager.shell("pm enable $packageName")
            loadApps()
        }
    }

    fun clearData(packageName: String) {
        viewModelScope.launch {
            AdbConnectionManager.shell("pm clear $packageName")
        }
    }

    fun launchApp(packageName: String) {
        viewModelScope.launch {
            // Use Monkey to find and launch the main activity. 1 is the count of events.
            AdbConnectionManager.shell("monkey -p $packageName -c android.intent.category.LAUNCHER 1")
            Log.i("AppManager", "Launched: $packageName")
        }
    }

    fun updateSearchQuery(query: String) {
        _state.value = _state.value.copy(searchQuery = query)
    }

    val filteredApps: List<AppInfo>
        get() = _state.value.apps.filter { 
            it.packageName.contains(_state.value.searchQuery, ignoreCase = true) 
        }
}
