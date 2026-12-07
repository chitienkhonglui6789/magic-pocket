package com.magicpocket.app.di

import android.content.Context
import com.magicpocket.app.BuildConfig
import com.magicpocket.app.platform.lock.AppLockManager
import com.magicpocket.app.platform.notification.NotificationHelper
import com.magicpocket.app.platform.shortcut.ShortcutUpdater
import com.magicpocket.app.platform.widget.WidgetUpdater
import com.magicpocket.app.platform.worker.ReminderScheduler
import com.magicpocket.data.backup.BackupManager
import com.magicpocket.data.backup.CsvExporter
import com.magicpocket.data.backup.SafetyBackupStore
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.data.logging.LocalLogRepositoryImpl
import com.magicpocket.data.preferences.PreferencesDataStore
import com.magicpocket.data.repository.PocketRepositoryImpl
import com.magicpocket.data.repository.TransactionRepositoryImpl
import com.magicpocket.domain.repository.AppErrorLogRepository
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.usecase.AddTransaction
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.ReconcilePocketBalance
import com.magicpocket.domain.usecase.RestoreDeletedTransaction
import com.magicpocket.domain.usecase.UpdateTransaction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class AppContainer(
    context: Context,
) {
    private val appContext: Context = context.applicationContext

    val clock: AppClock by lazy { SystemAppClock() }
    val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
    val mainDispatcher: CoroutineDispatcher = Dispatchers.Main

    val errorLogRepository: AppErrorLogRepository by lazy {
        LocalLogRepositoryImpl(
            filesDir = appContext.filesDir,
            clock = clock,
            ioDispatcher = ioDispatcher,
        )
    }

    val logger: AppLogger by lazy {
        AppLogger(errorLogRepository = errorLogRepository)
    }

    val database: MagicPocketDatabase by lazy {
        MagicPocketDatabase.create(
            context = appContext,
            clock = clock,
        )
    }

    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesDataStore(
            context = appContext,
            logger = logger,
        )
    }

    val pocketRepository: PocketRepository by lazy {
        PocketRepositoryImpl(
            database = database,
            pocketDao = database.pocketDao(),
            logger = logger,
        )
    }

    val transactionRepository: TransactionRepository by lazy {
        TransactionRepositoryImpl(
            transactionDao = database.transactionDao(),
            logger = logger,
        )
    }

    val safetyBackupStore: SafetyBackupStore by lazy {
        SafetyBackupStore(
            filesDir = appContext.filesDir,
            clock = clock,
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            database = database,
            pocketDao = database.pocketDao(),
            transactionDao = database.transactionDao(),
            preferencesRepository = preferencesRepository,
            safetyBackupStore = safetyBackupStore,
            clock = clock,
            appVersion = BuildConfig.VERSION_NAME,
            logger = logger,
            ioDispatcher = ioDispatcher,
        )
    }

    val csvExporter: CsvExporter by lazy {
        CsvExporter(
            transactionDao = database.transactionDao(),
            pocketDao = database.pocketDao(),
            clock = clock,
            logger = logger,
            ioDispatcher = ioDispatcher,
        )
    }

    val addTransaction: AddTransaction by lazy {
        AddTransaction(
            transactionRepository = transactionRepository,
            pocketRepository = pocketRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val updateTransaction: UpdateTransaction by lazy {
        UpdateTransaction(
            transactionRepository = transactionRepository,
            pocketRepository = pocketRepository,
            clock = clock,
        )
    }

    val deleteTransaction: DeleteTransaction by lazy {
        DeleteTransaction(
            transactionRepository = transactionRepository,
        )
    }

    val restoreDeletedTransaction: RestoreDeletedTransaction by lazy {
        RestoreDeletedTransaction(
            transactionRepository = transactionRepository,
        )
    }

    val reconcilePocketBalance: ReconcilePocketBalance by lazy {
        ReconcilePocketBalance(
            pocketRepository = pocketRepository,
            addTransaction = addTransaction,
        )
    }

    val notificationHelper: NotificationHelper by lazy {
        NotificationHelper(
            context = appContext,
        )
    }

    val appLockManager: AppLockManager by lazy {
        AppLockManager(
            preferencesRepository = preferencesRepository,
            clock = clock,
            ioDispatcher = ioDispatcher,
            mainDispatcher = mainDispatcher,
        )
    }

    val widgetRefreshHook: WidgetRefreshHook by lazy {
        WidgetUpdater(
            context = appContext,
            preferencesRepository = preferencesRepository,
        )
    }

    val shortcutRefreshHook: ShortcutRefreshHook by lazy {
        ShortcutUpdater(
            context = appContext,
        )
    }

    val reminderSchedulerHook: ReminderSchedulerHook by lazy {
        ReminderScheduler(
            context = appContext,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val appLockController: AppLockController
        get() = appLockManager

    val dogfoodTelemetryHook: DogfoodTelemetryHook by lazy {
        DogfoodTelemetryBridge.createHook(
            context = appContext,
            transactionRepository = transactionRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
            ioDispatcher = ioDispatcher,
        )
    }
}
