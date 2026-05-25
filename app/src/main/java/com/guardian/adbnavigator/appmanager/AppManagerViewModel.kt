package com.guardian.adbnavigator.appmanager

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.adbnavigator.core.AdbConnectionManager
import com.guardian.adbnavigator.voice.CommandResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class AppInfo(
    val packageName: String,
    val name: String = "",
    val isSystemApp: Boolean = false,
    val isEnabled: Boolean = true
)

data class ServiceInfo(
    val packageName: String,
    val serviceName: String,
    val pid: String = ""
)

class AppManagerViewModel : ViewModel() {

    data class AppManagerState(
        val apps: List<AppInfo> = emptyList(),
        val services: List<ServiceInfo> = emptyList(),
        val isLoading: Boolean = false,
        val selectedTab: Int = 0, // 0: Apps, 1: Services
        val searchQuery: String = "",
        val error: String? = null
    )

    private val _state = MutableStateFlow(AppManagerState())
    val state: StateFlow<AppManagerState> = _state

    init {
        // AUTO-RECOVERY: Clear and reload when the Shadow Bridge shifts IPs
        viewModelScope.launch {
            AdbConnectionManager.state.collect { connState ->
                if (connState is AdbConnectionManager.State.Connected) {
                    Log.i("AppManager", "Bridge Established to ${connState.host}. Re-ingesting Apps...")
                    loadApps()
                } else if (connState is AdbConnectionManager.State.Disconnected) {
                    _state.value = _state.value.copy(apps = emptyList(), services = emptyList())
                }
            }
        }
    }

    fun setTab(tab: Int) {
        _state.value = _state.value.copy(selectedTab = tab)
        if (tab == 0 && _state.value.apps.isEmpty()) loadApps()
        if (tab == 1 && _state.value.services.isEmpty()) loadServices()
    }

    fun loadApps() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            try {
                // Shell Pulse: High-speed package list
                val response = AdbConnectionManager.shell("pm list packages -f -u")
                val appList = response.output.lines()
                    .filter { line -> line.startsWith("package:") }
                    .map { line ->
                        val pkg = line.substringAfterLast("=")
                        AppInfo(packageName = pkg, name = pkg.substringAfterLast("."))
                    }
                    .sortedBy { app -> app.packageName }
                
                _state.value = _state.value.copy(apps = appList, isLoading = false)
                
                // SYNC WITH NITRO AI: Push package list to Neural Command Resolver
                CommandResolver.updateAppCache(appList.map { it.packageName })
            } catch (e: Exception) {
                Log.e("AppManager", "Load Apps failed", e)
                _state.value = _state.value.copy(error = e.message, isLoading = false)
            }
        }
    }

    /**
     * THE HACK: Live Background Service Ingestion
     * Scans for 'ServiceRecord' entries in the activity manager pulse.
     */
    fun loadServices() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            try {
                // High-Privilege Service Pulse
                val response = AdbConnectionManager.shell("dumpsys activity services")
                val serviceList = mutableListOf<ServiceInfo>()
                
                // Pattern Search: ServiceRecord{... u0 pkg/.name}
                response.output.lines().forEach { line ->
                    if (line.contains("ServiceRecord{")) {
                        val record = line.substringAfter("{").substringBefore("}")
                        val parts = record.split(" ")
                        val pkgPart = parts.lastOrNull { "/" in it }
                        if (pkgPart != null) {
                            val pkg = pkgPart.substringBefore("/")
                            val name = pkgPart.substringAfter("/")
                            serviceList.add(ServiceInfo(packageName = pkg, serviceName = name))
                        }
                    }
                }
                
                _state.value = _state.value.copy(services = serviceList.distinctBy { svc -> svc.packageName + svc.serviceName }, isLoading = false)
            } catch (e: Exception) {
                Log.e("AppManager", "Load Services failed", e)
                _state.value = _state.value.copy(error = e.message, isLoading = false)
            }
        }
    }

    fun forceStop(packageName: String) {
        viewModelScope.launch {
            AdbConnectionManager.shell("am force-stop $packageName")
            loadServices() // Refresh pulse
        }
    }

    fun clearData(packageName: String) {
        viewModelScope.launch { AdbConnectionManager.shell("pm clear $packageName") }
    }

    fun launchApp(packageName: String) {
        viewModelScope.launch {
            AdbConnectionManager.shell("monkey -p $packageName -c android.intent.category.LAUNCHER 1")
        }
    }

    fun disableApp(packageName: String) {
        viewModelScope.launch { 
            AdbConnectionManager.shell("pm disable-user --user 0 $packageName") 
            loadApps()
        }
    }

    fun enableApp(packageName: String) {
        viewModelScope.launch { 
            AdbConnectionManager.shell("pm enable $packageName") 
            loadApps()
        }
    }

    fun uninstallApp(packageName: String) {
        viewModelScope.launch {
            AdbConnectionManager.shell("pm uninstall $packageName")
            loadApps()
        }
    }

    fun updateSearchQuery(query: String) {
        _state.value = _state.value.copy(searchQuery = query)
    }
}
