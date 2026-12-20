package com.dex.dw.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dex.dw.DexApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? DexApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        DexWorkScheduler.schedulePeriodicSync(context)

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val remaining = app.container.focusRepository.reconcileAfterRestart()
                val active = app.container.focusRepository.getActiveSession()
                if (active != null && (remaining > 0L || active.status == "PAUSED")) {
                    FocusTimerService.start(context, FocusTimerService.ACTION_RECONCILE)
                }
                app.container.challengeRepository.evaluateActiveChallenges()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
