// ============================================================
// core/KeyGenerationManager.kt (The Nitro Identity Forge)
// ============================================================
package com.guardian.adbnavigator.core

import android.util.Base64
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey

/**
 * KeyGenerationManager - Generates ADB-Compatible RSA Keys
 * This allows each device to have its own unique "Heritage Identity"
 */
object KeyGenerationManager {

    /**
     * Generates a new 2048-bit RSA KeyPair and saves it in the specific ADB format.
     */
    fun forgeNewIdentity(targetDir: File): Boolean {
        return try {
            val keyGen = KeyPairGenerator.getInstance("RSA")
            keyGen.initialize(2048, SecureRandom())
            val keyPair = keyGen.generateKeyPair()

            val private = keyPair.private as RSAPrivateKey
            val public = keyPair.public as RSAPublicKey

            // 1. Save Private Key (Dadb expects PKCS8 or OpenSSL format)
            // For Dadb, we can just save private.encoded
            val privFile = File(targetDir, "adbkey")
            privFile.writeBytes(private.encoded)

            // 2. Save Public Key in ADB format: "Base64(pub_key) user@host\n"
            val pubBase64 = Base64.encodeToString(public.encoded, Base64.NO_WRAP)
            val pubBody = "$pubBase64 guardian@navigator\n"
            
            val pubFile = File(targetDir, "adbkey.pub")
            pubFile.writeText(pubBody)

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Optional: Helper to check if keys already exist
     */
    fun hasIdentity(targetDir: File): Boolean {
        return File(targetDir, "adbkey").exists() && File(targetDir, "adbkey.pub").exists()
    }
}
