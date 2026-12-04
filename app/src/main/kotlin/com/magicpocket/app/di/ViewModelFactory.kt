package com.magicpocket.app.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.magicpocket.app.BuildConfig
import com.magicpocket.app.feature.entry.EntryRouteArgs
import com.magicpocket.app.feature.entry.EntryViewModel
import com.magicpocket.app.feature.history.HistoryRouteArgs
import com.magicpocket.app.feature.history.HistoryViewModel
import com.magicpocket.app.feature.pockets.PocketsViewModel
import com.magicpocket.app.feature.settings.SettingsViewModel
import com.magicpocket.app.feature.stats.StatsViewModel

class EntryViewModelFactory(
    private val container: AppContainer,
    private val args: EntryRouteArgs,
    private val isQuickAddLockedMode: Boolean,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(EntryViewModel::class.java)) {
            return EntryViewModel(
                args = args,
                isQuickAddLockedMode = isQuickAddLockedMode,
                addTransaction = container.addTransaction,
                updateTransaction = container.updateTransaction,
                deleteTransaction = container.deleteTransaction,
                restoreDeletedTransaction = container.restoreDeletedTransaction,
                toggleNoSpendDay = container.toggleNoSpendDay,
                pocketRepository = container.pocketRepository,
                categoryRepository = container.categoryRepository,
                transactionRepository = container.transactionRepository,
                dayMarkRepository = container.dayMarkRepository,
                preferencesRepository = container.preferencesRepository,
                categorySuggester = container.categorySuggester,
                widgetRefreshHook = container.widgetRefreshHook,
                shortcutRefreshHook = container.shortcutRefreshHook,
                budgetAlertNotifier = container.budgetAlertNotifier,
                clock = container.clock,
                dogfoodTelemetryHook = container.dogfoodTelemetryHook,
                ioDispatcher = container.ioDispatcher,
                defaultDispatcher = container.defaultDispatcher,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

class HistoryViewModelFactory(
    private val container: AppContainer,
    private val args: HistoryRouteArgs,
    private val openQuickCategorizeImmediately: Boolean = false,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HistoryViewModel::class.java)) {
            return HistoryViewModel(
                initialArgs = args,
                openQuickCategorizeImmediately = openQuickCategorizeImmediately,
                transactionRepository = container.transactionRepository,
                categoryRepository = container.categoryRepository,
                pocketRepository = container.pocketRepository,
                dayMarkRepository = container.dayMarkRepository,
                preferencesRepository = container.preferencesRepository,
                deleteTransactionUseCase = container.deleteTransaction,
                restoreDeletedTransaction = container.restoreDeletedTransaction,
                widgetRefreshHook = container.widgetRefreshHook,
                shortcutRefreshHook = container.shortcutRefreshHook,
                budgetAlertNotifier = container.budgetAlertNotifier,
                clock = container.clock,
                dogfoodTelemetryHook = container.dogfoodTelemetryHook,
                defaultDispatcher = container.defaultDispatcher,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

class PocketsViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PocketsViewModel::class.java)) {
            return PocketsViewModel(
                pocketRepository = container.pocketRepository,
                reconcilePocketBalance = container.reconcilePocketBalance,
                deleteTransaction = container.deleteTransaction,
                widgetRefreshHook = container.widgetRefreshHook,
                clock = container.clock,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

class StatsViewModelFactory(
    private val container: AppContainer,
    private val openRecapImmediately: Boolean = false,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(StatsViewModel::class.java)) {
            return StatsViewModel(
                openRecapImmediately = openRecapImmediately,
                getMonthlyStats = container.getMonthlyStats,
                getWeeklyRecap = container.getWeeklyRecap,
                syncBudgetAlertState = container.syncBudgetAlertState,
                transactionRepository = container.transactionRepository,
                categoryRepository = container.categoryRepository,
                dayMarkRepository = container.dayMarkRepository,
                preferencesRepository = container.preferencesRepository,
                clock = container.clock,
                ioDispatcher = container.ioDispatcher,
                defaultDispatcher = container.defaultDispatcher,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

class SettingsViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            return SettingsViewModel(
                appVersion = BuildConfig.VERSION_NAME,
                preferencesRepository = container.preferencesRepository,
                categoryRepository = container.categoryRepository,
                transactionRepository = container.transactionRepository,
                appErrorLogRepository = container.errorLogRepository,
                syncBudgetAlertState = container.syncBudgetAlertState,
                refreshCategorySortOrder = container.refreshCategorySortOrder,
                backupManager = container.backupManager,
                csvExporter = container.csvExporter,
                widgetRefreshHook = container.widgetRefreshHook,
                shortcutRefreshHook = container.shortcutRefreshHook,
                reminderSchedulerHook = container.reminderSchedulerHook,
                appLockController = container.appLockController,
                clock = container.clock,
                ioDispatcher = container.ioDispatcher,
                isDogfoodAvailable = container.dogfoodTelemetryHook.isAvailable,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
