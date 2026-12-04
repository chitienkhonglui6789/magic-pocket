package com.magicpocket.app.platform.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.domain.repository.PreferencesRepository
import kotlinx.coroutines.CancellationException

class WidgetUpdater(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository,
) : WidgetRefreshHook {
    override suspend fun refresh() {
        try {
            val manager = GlanceAppWidgetManager(context)
            val ids = manager.getGlanceIds(MagicPocketWidget::class.java)
            val placed = ids.isNotEmpty()

            val prefs = preferencesRepository.getSnapshot()
            if (prefs.widgetPlaced != placed) {
                preferencesRepository.update { it.copy(widgetPlaced = placed) }
            }

            if (placed) {
                MagicPocketWidget().updateAll(context)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Widget refresh is best-effort
        }
    }
}
