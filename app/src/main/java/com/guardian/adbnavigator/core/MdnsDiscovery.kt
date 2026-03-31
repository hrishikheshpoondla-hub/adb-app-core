// ============================================================
// core/MdnsDiscovery.kt (The Nitro Discovery Pulse)
// ============================================================
package com.guardian.adbnavigator.core

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log

/**
 * MdnsDiscovery - Hunts for Wireless ADB signature on the network.
 * Allows the Infinix Master to find the Samsung Target's persistent (but shifting) port.
 */
class MdnsDiscovery(context: Context, private val onServiceFound: (String, Int) -> Unit) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val SERVICE_TYPE = "_adb-tls-connect._tcp." // ADB MDNS Signature

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String) {
            Log.d("Mdns", "Nitro Hunt Started: $regType")
        }

        override fun onServiceFound(service: NsdServiceInfo) {
            Log.d("Mdns", "Target Spotted: ${service.serviceName}")
            nsdManager.resolveService(service, resolveListener)
        }

        override fun onServiceLost(service: NsdServiceInfo) {
            Log.d("Mdns", "Target Lost: ${service.serviceName}")
        }

        override fun onDiscoveryStopped(regType: String) {}
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            nsdManager.stopServiceDiscovery(this)
        }
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            nsdManager.stopServiceDiscovery(this)
        }
    }

    private val resolveListener = object : NsdManager.ResolveListener {
        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            Log.e("Mdns", "Failed to lock onto target: $errorCode")
        }

        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
            Log.d("Mdns", "Target Locked! ${serviceInfo.host}:${serviceInfo.port}")
            onServiceFound(serviceInfo.host.hostAddress ?: "", serviceInfo.port)
        }
    }

    fun start() {
        Log.i("Mdns", "Engaging Nitro Discovery Pulse...")
        nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
    }

    fun stop() {
        nsdManager.stopServiceDiscovery(discoveryListener)
    }
}
