package com.magicpocket.app.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.magicpocket.app.BuildConfig
import com.magicpocket.app.feature.entry.EntryRouteArgs
import com.magicpocket.app.feature.entry.EntryViewModel
import com.magicpocket.app.feature.pockets.PocketDetailViewModel
import com.magicpocket.app.feature.pockets.PocketsViewModel
import com.magicpocket.app.feature.settings.SettingsViewModel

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
                pocketRepository = container.pocketRepository,
                transactionRepository = container.transactionRepository,
                preferencesRepository = container.preferencesRepository,
                widgetRefreshHook = container.widgetRefreshHook,
                shortcutRefreshHook = container.shortcutRefreshHook,
                clock = container.clock,
                dogfoodTelemetryHook = container.dogfoodTelemetryHook,
                ioDispatcher = container.ioDispatcher,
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
                transactionRepository = container.transactionRepository,
                reconcilePocketBalance = container.reconcilePocketBalance,
                deleteTransaction = container.deleteTransaction,
                widgetRefreshHook = container.widgetRefreshHook,
                clock = container.clock,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

class PocketDetailViewModelFactory(
    private val container: AppContainer,
    private val pocketId: Long,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PocketDetailViewModel::class.java)) {
            return PocketDetailViewModel(
                pocketId = pocketId,
                pocketRepository = container.pocketRepository,
                transactionRepository = container.transactionRepository,
                reconcilePocketBalance = container.reconcilePocketBalance,
                deleteTransactionUseCase = container.deleteTransaction,
                restoreDeletedTransaction = container.restoreDeletedTransaction,
                widgetRefreshHook = container.widgetRefreshHook,
                clock = container.clock,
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
                transactionRepository = container.transactionRepository,
                appErrorLogRepository = container.errorLogRepository,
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
