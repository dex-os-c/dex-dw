package com.dex.dw.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.dex.dw.DexApplication
import com.dex.dw.domain.blocking.ForegroundDecision
import com.dex.dw.ui.intervention.AppBlockedActivity
import com.dex.dw.ui.intervention.MindfulInterventionActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Observes only TYPE_WINDOW_STATE_CHANGED events to detect foreground app switches.
 * canRetrieveWindowContent is false in XML config; zero screen text or keystrokes are read.
 */
class DexMonitorService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var lastHandledPackage: String = ""

    @Volatile
    private var lastHandledTimestamp: Long = 0L

    @Volatile
    private var lastLaunchedInterventionPkg: String = ""

    @Volatile
    private var lastLaunchedInterventionAt: Long = 0L

    @Volatile
    private var lastLaunchedBlockPkg: String = ""

    @Volatile
    private var lastLaunchedBlockAt: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return

        val app = application as? DexApplication ?: return
        val container = app.container

        if (pkg == "android" || container.essentialPackages.isExempt(pkg)) {
            return
        }

        val now = System.currentTimeMillis()
        if (pkg == lastHandledPackage && now - lastHandledTimestamp < 700L) {
            return
        }
        lastHandledPackage = pkg
        lastHandledTimestamp = now

        serviceScope.launch {
            container.usageRepository.syncTodayIfStale(minIntervalMs = 45_000L, nowMillis = now)

            val decision = container.rulesRepository.evaluateForegroundApp(pkg, nowMillis = now)
            when (decision) {
                ForegroundDecision.Allow -> Unit

                is ForegroundDecision.Block -> {
                    if (pkg == lastLaunchedBlockPkg && now - lastLaunchedBlockAt < 1_500L) {
                        return@launch
                    }
                    lastLaunchedBlockPkg = pkg
                    lastLaunchedBlockAt = now

                    val appName = container.installedAppsProvider.getAppName(pkg)
                    val intent = AppBlockedActivity.createIntent(
                        context = this@DexMonitorService,
                        packageName = pkg,
                        appName = appName,
                        title = decision.title,
                        detail = decision.detail,
                        strictMode = decision.strictMode,
                        emergencyAllowed = decision.emergencyAllowed
                    )
                    runCatching { startActivity(intent) }
                }

                is ForegroundDecision.MindfulIntervention -> {
                    if (pkg == lastLaunchedInterventionPkg && now - lastLaunchedInterventionAt < 3_000L) {
                        return@launch
                    }
                    lastLaunchedInterventionPkg = pkg
                    lastLaunchedInterventionAt = now

                    val appName = container.installedAppsProvider.getAppName(pkg)
                    val todayUsage = container.usageRepository.getTodayUsageForPackage(pkg)
                    val intent = MindfulInterventionActivity.createIntent(
                        context = this@DexMonitorService,
                        packageName = pkg,
                        appName = appName,
                        delaySeconds = decision.delaySeconds,
                        graceMinutes = decision.graceMinutes,
                        todayUsageMillis = todayUsage
                    )
                    runCatching { startActivity(intent) }
                }
            }
        }
    }

    override fun onInterrupt() {
        // Nothing to clean up synchronously
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
