package com.magicpocket.app.platform.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.magicpocket.app.MagicPocketApplication

class MidnightWidgetWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? MagicPocketApplication ?: return Result.success()
        val container = app.container
        container.widgetRefreshHook.refresh()
        container.reminderSchedulerHook.rescheduleAll()
        return Result.success()
    }
}
