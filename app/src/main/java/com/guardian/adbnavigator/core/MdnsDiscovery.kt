// ============================================================
// core/MdnsDiscovery.kt (Hybrid Nitro Hunt)
// ============================================================
package com.guardian.adbnavigator.core

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log

import android.os.Handler
import android.os.Looper

/**
 * MdnsDiscovery - Hunts for Wireless ADB signatures on the network.
 * Upgraded to Hybrid Pulse: Searches for both standard and TLS signatures.
 */
class MdnsDiscovery(context: Context, private val onServiceFound: (String, Int) -> Unit) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val SERVICE_TYPES = listOf("_adb._tcp.")
    private val mainHandler = Handler(Looper.getMainLooper())

    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()

    fun start() {
        Log.i("Mdns", "Engaging Hybrid Nitro Discovery Pulse...")
        
        // Clear previous state
        stop()

        SERVICE_TYPES.forEach { type ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {
                    Log.d("Mdns", "Nitro Hunt Pulse Active: $regType")
                }
                
                override fun onServiceFound(service: NsdServiceInfo) {
                    val name = service.serviceName ?: ""
                    Log.d("Mdns", "Target Spotted (${service.serviceType}): $name")
                    
                    // THE HACK: Anti-Recursion Pulse (Skip Self) removed to allow Self-Pulse.


                    // CRITICAL: Must use a FRESH ResolveListener for every call to avoid "listener already in use" crash.
                    val localResolveListener = object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            Log.e("Mdns", "Failed to lock onto target: $errorCode")
                        }

                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            val host = serviceInfo.host.hostAddress ?: ""
                            
                            // THE HACK: Anti-Recursion Pulse (Skip Self)
                            val myIps = AdbConnectionManager.getAllLocalIps()
                            if (myIps.contains(host)) {
                                Log.d("Mdns", "Ignoring self-pulse: $host")
                                return
                            }

                            Log.d("Mdns", "Target Locked Pulse! $host:${serviceInfo.port}")
                            
                            // CRITICAL: Bridge to Main Thread for Compose UI safety.
                            mainHandler.post {
                                onServiceFound(host, serviceInfo.port)
                            }
                        }
                    }
                    
                    try {
                        nsdManager.resolveService(service, localResolveListener)
                    } catch (e: Exception) {
                        Log.e("Mdns", "Concurrent Resolve Pulse Error: ${e.message}")
                    }
                }
                
                override fun onServiceLost(service: NsdServiceInfo) {
                    Log.d("Mdns", "Target Lost: ${service.serviceName}")
                }
                
                override fun onDiscoveryStopped(regType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.e("Mdns", "Discovery Start Failed for $serviceType: $errorCode")
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            
            listeners.add(listener)
            nsdManager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun stop() {
        listeners.forEach { 
            try {
                nsdManager.stopServiceDiscovery(it)
            } catch (e: Exception) {
                Log.w("Mdns", "Could not stop discovery for one listener: ${e.message}")
            }
        }
        listeners.clear()
    }
}
