package com.magicpocket.app.platform.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.magicpocket.app.MagicPocketApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NoSpendReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        if (intent?.action != ACTION_MARK_NO_SPEND) return
        val pendingResult: PendingResult? = goAsync()
        val app = context.applicationContext as? MagicPocketApplication
        if (app == null) {
            pendingResult?.finish()
            return
        }
        val container = app.container
        CoroutineScope(SupervisorJob() + container.ioDispatcher).launch {
            try {
                container.toggleNoSpendDay.markNoSpend()
                container.notificationHelper.cancelDailyReminder()
                container.widgetRefreshHook.refresh()
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_NO_SPEND = "com.magicpocket.app.action.MARK_NO_SPEND"
    }
}
