package com.example.mobileaudit

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object LicenseManager {

    private const val PREFS = "mobile_audit_license"
    private const val KEY_ACTIVATED = "activated_key"
    private const val KEY_TIER = "activated_tier"
    private const val HMAC_SECRET = "ZSS-MOBILE-AUDIT-FORENSIC-2026-KEYGEN-V6"

    @SuppressLint("HardwareIds")
    fun getHardwareId(context: Context): String {
        val androidId = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN"
        } catch (_: Exception) {
            "UNKNOWN"
        }
        val raw = "$androidId|${Build.MANUFACTURER}|${Build.MODEL}|${Build.BOARD}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02X".format(it) }.take(12)
        return "MA-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    fun expectedKey(hardwareId: String, tier: String): String {
        val cleanId = hardwareId.trim().uppercase(Locale.ROOT).replace("\\s+".toRegex(), "")
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(HMAC_SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal("$cleanId|$tier".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02X".format(it) }.take(12)
        return "ZSS-$tier-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    fun verifyAndActivate(context: Context, inputKey: String): Boolean {
        val clean = inputKey.trim().uppercase(Locale.ROOT).replace("\\s+".toRegex(), "")
        val hwId = getHardwareId(context)
        val proKey = expectedKey(hwId, "PRO")
        val stdKey = expectedKey(hwId, "STD")
        val tier = when (clean) {
            proKey -> "PRO"
            stdKey -> "STD"
            else -> return false
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVATED, clean)
            .putString(KEY_TIER, tier)
            .apply()
        return true
    }

    fun isActivated(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_ACTIVATED, null) ?: return false
        val hwId = getHardwareId(context)
        return saved == expectedKey(hwId, "PRO") || saved == expectedKey(hwId, "STD")
    }

    fun getTier(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TIER, "UNLICENSED") ?: "UNLICENSED"
    }
}
