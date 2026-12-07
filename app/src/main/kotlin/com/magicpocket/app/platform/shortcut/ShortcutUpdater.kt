package com.magicpocket.app.platform.shortcut

import android.content.Context
import androidx.core.content.pm.ShortcutManagerCompat
import com.magicpocket.app.di.ShortcutRefreshHook
import kotlinx.coroutines.CancellationException

class ShortcutUpdater(
    private val context: Context,
) : ShortcutRefreshHook {
    override suspend fun refreshDynamicShortcuts() {
        try {
            ShortcutManagerCompat.removeAllDynamicShortcuts(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Launcher shortcut cleanup is best-effort
        }
    }
}
