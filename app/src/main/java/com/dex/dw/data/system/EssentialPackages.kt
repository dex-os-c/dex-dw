package com.dex.dw.data.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.provider.Settings
import android.telecom.TelecomManager

/**
 * Protects essential system, emergency, dialer, launcher, and input-method packages
 * so Dex DW never interrupts critical calls, accessibility functions, or core navigation.
 */
class EssentialPackages(private val context: Context) {

    private val staticExemptions = setOf(
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.incallui",
        "com.google.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.dialer",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller"
    )

    fun isExempt(packageName: String): Boolean {
        if (packageName == context.packageName) return true
        if (packageName in staticExemptions) return true
        if (packageName == getDefaultDialerPackage()) return true
        if (packageName == getDefaultLauncherPackage()) return true
        if (packageName == getCurrentInputMethodPackage()) return true
        if (isVoiceCallActive()) return true
        return false
    }

    /**
     * Returns all known essential/system packages exempt from phone-free challenges
     * and app blocking rules.
     */
    fun exemptPackageSet(): Set<String> = buildSet {
        addAll(staticExemptions)
        add(context.packageName)
        add("com.dex.dw")
        add("com.dex.dw.debug")
        add("com.android.settings")
        getDefaultLauncherPackage()?.let(::add)
        getDefaultDialerPackage()?.let(::add)
        getCurrentInputMethodPackage()?.let(::add)
    }

    fun getDefaultLauncherPackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName
    }

    fun getDefaultDialerPackage(): String? {
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        return runCatching { telecom?.defaultDialerPackage }.getOrNull()
    }

    fun getCurrentInputMethodPackage(): String? {
        val ime = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: return null
        return ime.substringBefore('/').takeIf { it.isNotBlank() }
    }

    fun isVoiceCallActive(): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val mode = audio.mode
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }
}
