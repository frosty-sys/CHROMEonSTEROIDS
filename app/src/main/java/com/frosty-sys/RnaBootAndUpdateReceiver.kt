package com.frostysys

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.frostysys.ui.tv.RnaTriggersExecutor
import com.frostysys.ui.tv.TvProfilePersistenceStore
import com.frostysys.ui.tv.TvResourceOptimizer
import com.frostysys.ui.tv.TvScreenTimeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RnaBootAndUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appCtx = context.applicationContext
        if (action == Intent.ACTION_SHUTDOWN || action == "android.intent.action.QUICKBOOT_POWEROFF") {
            TvScreenTimeEngine.onScreenOffOrShutdown(appCtx)
            return
        }
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            TvProfilePersistenceStore.ensureProfilesSyncedOnBootOrUpdate(appCtx)
            TvScreenTimeEngine.recordForegroundPackage(appCtx, appCtx.packageName)

            val isBootEvent = action != Intent.ACTION_MY_PACKAGE_REPLACED
            if (isBootEvent) {
                RnaTriggersExecutor.handleDeviceBootOnce(
                    context = appCtx,
                    fromAccessibilityService = false
                )
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        TvResourceOptimizer.runStartupAppBlocker(appCtx)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}


