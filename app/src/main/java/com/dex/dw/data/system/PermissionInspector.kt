package com.dex.dw.data.system

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.dex.dw.service.DexMonitorService

data class PermissionStatus(
    val usageAccessGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val notificationsGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val isSideloaded: Boolean = false
)

class PermissionInspector(private val context: Context) {

    fun inspect(): PermissionStatus = PermissionStatus(
        usageAccessGranted = hasUsageAccess(),
        accessibilityEnabled = isAccessibilityServiceEnabled(),
        notificationsGranted = hasNotificationPermission(),
        batteryOptimizationIgnored = isIgnoringBatteryOptimizations(),
        isSideloaded = detectSideloadedInstall()
    )

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Checks both AccessibilityManager's live bound-service list and Settings.Secure so
     * Android 14-16 devices report accurate status even while transitioning states.
     */
    fun isAccessibilityServiceEnabled(): Boolean {
        val expectedComponent = ComponentName(context, DexMonitorService::class.java)

        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val activeMatch = runCatching {
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { info ->
                    val si = info.resolveInfo?.serviceInfo ?: return@any false
                    si.packageName == context.packageName && si.name == expectedComponent.className
                } == true
        }.getOrDefault(false)
        if (activeMatch) return true

        val enabledFlag = runCatching {
            Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
        }.getOrDefault(0)
        if (enabledFlag != 1) return false

        val expectedFull = expectedComponent.flattenToString()
        val expectedShort = expectedComponent.flattenToShortString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        return enabledServices.split(':').any {
            it.equals(expectedFull, ignoreCase = true) || it.equals(expectedShort, ignoreCase = true)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * On Android 13-16, APKs installed outside a store (e.g., from Files/Downloads) trigger
     * Enhanced Confirmation Mode ("Restricted setting") for Accessibility and Usage Access.
     */
    private fun detectSideloadedInstall(): Boolean {
        return runCatching {
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
            installer == null || installer == "com.google.android.packageinstaller" ||
                installer == "com.android.packageinstaller"
        }.getOrDefault(true)
    }

    /**
     * Opens Dex DW's App Info screen where users can unlock Android 13-16's official
     * "⋮ Menu → Allow restricted settings" toggle before enabling Accessibility.
     */
    fun appInfoSettingsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun usageAccessIntent(): Intent {
        val targeted = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (targeted.resolveActivity(context.packageManager) != null) {
            targeted
        } else {
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun accessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun notificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * Opens the system battery optimization settings list without requiring the privileged
     * REQUEST_IGNORE_BATTERY_OPTIMIZATIONS manifest permission.
     */
    fun batterySettingsIntent(): Intent {
        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (listIntent.resolveActivity(context.packageManager) != null) {
            listIntent
        } else {
            appInfoSettingsIntent()
        }
    }

    fun openSafely(intent: Intent): Boolean {
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(appInfoSettingsIntent())
                true
            }.getOrDefault(false)
        }
    }
}
