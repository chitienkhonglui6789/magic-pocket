package com.magicpocket.app.platform.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.magicpocket.app.MagicPocketApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MagicPocketWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MagicPocketWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        updateWidgetPlacedFlag(context, placed = true)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        updateWidgetPlacedFlag(context, placed = false)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        if (appWidgetIds.isNotEmpty()) {
            updateWidgetPlacedFlag(context, placed = true)
        }
    }

    private fun updateWidgetPlacedFlag(
        context: Context,
        placed: Boolean,
    ) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? MagicPocketApplication
        if (app == null) {
            pendingResult.finish()
            return
        }
        val container = app.container
        CoroutineScope(SupervisorJob() + container.ioDispatcher).launch {
            try {
                container.preferencesRepository.update { current ->
                    if (current.widgetPlaced == placed) {
                        current
                    } else {
                        current.copy(widgetPlaced = placed)
                    }
                }
                container.reminderSchedulerHook.rescheduleAll()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
