package com.magicpocket.app.platform.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.magicpocket.app.MagicPocketApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        val action = intent?.action ?: return
        if (action !in HANDLED_ACTIONS) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? MagicPocketApplication
        if (app == null) {
            pendingResult.finish()
            return
        }
        val container = app.container
        CoroutineScope(SupervisorJob() + container.ioDispatcher).launch {
            try {
                container.reminderSchedulerHook.rescheduleAll()
                container.widgetRefreshHook.refresh()
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val HANDLED_ACTIONS =
            setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
            )
    }
}
