package com.magicpocket.app.platform.shortcut

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import com.magicpocket.app.MainActivity
import com.magicpocket.app.di.DogfoodIntents
import com.magicpocket.app.di.EntryLaunchSource
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.ui.components.CategoryIcons
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ShortcutUpdater(
    private val context: Context,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val clock: AppClock,
) : ShortcutRefreshHook {
    private val mutex = Mutex()
    private var lastSignature: List<ShortcutSignature>? = null

    override suspend fun refreshDynamicShortcuts() {
        mutex.withLock {
            try {
                val sinceMillis = clock.nowMillis() - LOOKBACK_DAYS * MILLIS_PER_DAY
                val usageCounts = transactionRepository.getCategoryUsageCountsSince(sinceMillis)
                val allCategories = categoryRepository.observeAll().first()

                val topCategories =
                    allCategories
                        .filter { !it.isHidden && (usageCounts[it.id] ?: 0) > 0 }
                        .sortedWith(
                            compareByDescending<com.magicpocket.domain.model.Category> {
                                usageCounts[it.id] ?: 0
                            }.thenBy { it.sortOrder },
                        ).take(MAX_DYNAMIC_SHORTCUTS)

                val signature =
                    topCategories.map { category ->
                        ShortcutSignature(
                            id = category.id,
                            name = category.name,
                            iconKey = category.iconKey,
                        )
                    }
                if (signature == lastSignature) {
                    return@withLock
                }

                val shortcuts =
                    topCategories.mapIndexed { index, category ->
                        val typeParam =
                            if (category.kind == CategoryKind.INCOME) {
                                "income"
                            } else {
                                "expense"
                            }
                        val intent =
                            Intent(
                                Intent.ACTION_VIEW,
                                "magicpocket://add?type=$typeParam&category=${category.id}".toUri(),
                                context,
                                MainActivity::class.java,
                            ).apply {
                                putExtra(DogfoodIntents.EXTRA_ENTRY_SOURCE, EntryLaunchSource.SHORTCUT.wireValue)
                            }
                        ShortcutInfoCompat
                            .Builder(context, "dyn_cat_${category.id}")
                            .setShortLabel(category.name)
                            .setLongLabel(category.name)
                            .setIcon(
                                IconCompat.createWithResource(
                                    context,
                                    CategoryIcons.drawableFor(category.iconKey),
                                ),
                            ).setRank(index)
                            .setIntent(intent)
                            .build()
                    }

                ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
                lastSignature = signature
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Launcher shortcut update is best-effort
            }
        }
    }

    private data class ShortcutSignature(
        val id: Long,
        val name: String,
        val iconKey: String,
    )

    companion object {
        private const val MAX_DYNAMIC_SHORTCUTS = 3
        private const val LOOKBACK_DAYS = 30L
        private const val MILLIS_PER_DAY = 86_400_000L
    }
}
