package com.guardian.adbnavigator.core

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.guardian.adbnavigator.voice.NimTtsEngine
import com.guardian.adbnavigator.voice.NimIntentResolver
import kotlinx.coroutines.*

/**
 * NITRO OMNI: Proactive Context-Aware Accessibility Agent
 * 
 * Runs autonomously in the background.
 * Sees everything on the screen in real-time without polling.
 * Capable of alerting the user if important changes happen.
 */
class NitroAccessibilityService : AccessibilityService() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    companion object {
        private var _lastElements: List<UiScout.UiElement> = emptyList()
        val lastElements: List<UiScout.UiElement> get() = _lastElements
    }

    private var lastAnalyzedApp = ""
    private var lastAnalysisTime = 0L

    // Keywords that trigger an immediate AI analysis of the screen
    private val triggerKeywords = listOf("error", "warning", "payment", "password", "urgent", "failed", "critical")

    override fun onServiceConnected() {
        super.onServiceConnected()
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_SPOKEN
            notificationTimeout = 500
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        this.serviceInfo = info
        Log.i("NitroOmni", "Omni Service Connected. Passive perception active.")
        
        serviceScope.launch {
            NimTtsEngine.speak(applicationContext, "Omni presence activated. I am monitoring the visual nexus.")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val rootNode = rootInActiveWindow ?: return

        val packageName = event.packageName?.toString() ?: return
        
        // Don't analyze ourselves endlessly
        if (packageName.contains("com.guardian.adbnavigator")) return

        val currentTime = System.currentTimeMillis()
        
        // Cooldown to prevent spamming the LLM
        if (currentTime - lastAnalysisTime < 10_000) return

        // Extract all text from the screen
        val screenText = extractText(rootNode)
        
        // Fast local check: Did the app change? Or did a critical keyword appear?
        val appChanged = packageName != lastAnalyzedApp
        val containsTrigger = triggerKeywords.any { screenText.contains(it, ignoreCase = true) }

        if (appChanged || containsTrigger) {
            lastAnalyzedApp = packageName
            lastAnalysisTime = currentTime

            analyzeAndAlert(packageName, screenText)
        }

        // Cache for Ralph (Instant Perception)
        _lastElements = UiScout.parseNodesRecursively(rootNode)
    }

    private fun analyzeAndAlert(packageName: String, screenText: String) {
        serviceScope.launch {
            try {
                Log.i("NitroOmni", "Analyzing context for $packageName...")
                
                // Truncate text to avoid massive payloads
                val safeText = if (screenText.length > 800) screenText.substring(0, 800) else screenText

                val alertMessage = NimIntentResolver.analyzeScreenContext(packageName, safeText)
                if (alertMessage != null && alertMessage.isNotBlank()) {
                    Log.i("NitroOmni", "Alert Triggered: $alertMessage")
                    NimTtsEngine.speak(applicationContext, alertMessage)
                }
                
            } catch (e: Exception) {
                Log.e("NitroOmni", "Analysis failed: ${e.message}")
            }
        }
    }

    private fun extractText(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""
        val sb = java.lang.StringBuilder()
        if (node.text != null) {
            sb.append(node.text).append(" ")
        }
        if (node.contentDescription != null) {
            sb.append(node.contentDescription).append(" ")
        }
        for (i in 0 until node.childCount) {
            sb.append(extractText(node.getChild(i)))
        }
        return sb.toString()
    }

    override fun onInterrupt() {
        Log.w("NitroOmni", "Omni Service Interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }
}
