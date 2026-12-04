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
import com.magicpocket.data.repository.CategoryRepositoryImpl
import com.magicpocket.data.repository.DayMarkRepositoryImpl
import com.magicpocket.data.repository.PocketRepositoryImpl
import com.magicpocket.data.repository.TransactionRepositoryImpl
import com.magicpocket.domain.logic.CategorySuggester
import com.magicpocket.domain.repository.AppErrorLogRepository
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.usecase.AddTransaction
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.GetMonthlyStats
import com.magicpocket.domain.usecase.GetWeeklyRecap
import com.magicpocket.domain.usecase.ReconcilePocketBalance
import com.magicpocket.domain.usecase.RefreshCategorySortOrder
import com.magicpocket.domain.usecase.RestoreDeletedTransaction
import com.magicpocket.domain.usecase.SyncBudgetAlertState
import com.magicpocket.domain.usecase.ToggleNoSpendDay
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

    val categoryRepository: CategoryRepository by lazy {
        CategoryRepositoryImpl(
            database = database,
            categoryDao = database.categoryDao(),
            transactionDao = database.transactionDao(),
            logger = logger,
        )
    }

    val transactionRepository: TransactionRepository by lazy {
        TransactionRepositoryImpl(
            database = database,
            transactionDao = database.transactionDao(),
            categoryDao = database.categoryDao(),
            dayMarkDao = database.dayMarkDao(),
            logger = logger,
        )
    }

    val dayMarkRepository: DayMarkRepository by lazy {
        DayMarkRepositoryImpl(
            dayMarkDao = database.dayMarkDao(),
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
            categoryDao = database.categoryDao(),
            transactionDao = database.transactionDao(),
            dayMarkDao = database.dayMarkDao(),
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
            categoryDao = database.categoryDao(),
            pocketDao = database.pocketDao(),
            clock = clock,
            logger = logger,
            ioDispatcher = ioDispatcher,
        )
    }

    val categorySuggester: CategorySuggester by lazy {
        CategorySuggester()
    }

    val addTransaction: AddTransaction by lazy {
        AddTransaction(
            transactionRepository = transactionRepository,
            pocketRepository = pocketRepository,
            categoryRepository = categoryRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val updateTransaction: UpdateTransaction by lazy {
        UpdateTransaction(
            transactionRepository = transactionRepository,
            pocketRepository = pocketRepository,
            categoryRepository = categoryRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val deleteTransaction: DeleteTransaction by lazy {
        DeleteTransaction(
            transactionRepository = transactionRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val restoreDeletedTransaction: RestoreDeletedTransaction by lazy {
        RestoreDeletedTransaction(
            transactionRepository = transactionRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val reconcilePocketBalance: ReconcilePocketBalance by lazy {
        ReconcilePocketBalance(
            pocketRepository = pocketRepository,
            addTransaction = addTransaction,
        )
    }

    val refreshCategorySortOrder: RefreshCategorySortOrder by lazy {
        RefreshCategorySortOrder(
            categoryRepository = categoryRepository,
            transactionRepository = transactionRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val syncBudgetAlertState: SyncBudgetAlertState by lazy {
        SyncBudgetAlertState(
            transactionRepository = transactionRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val toggleNoSpendDay: ToggleNoSpendDay by lazy {
        ToggleNoSpendDay(
            dayMarkRepository = dayMarkRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val getMonthlyStats: GetMonthlyStats by lazy {
        GetMonthlyStats(
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val getWeeklyRecap: GetWeeklyRecap by lazy {
        GetWeeklyRecap(
            transactionRepository = transactionRepository,
            dayMarkRepository = dayMarkRepository,
            categoryRepository = categoryRepository,
            pocketRepository = pocketRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
        )
    }

    val notificationHelper: NotificationHelper by lazy {
        NotificationHelper(
            context = appContext,
            preferencesRepository = preferencesRepository,
            ioDispatcher = ioDispatcher,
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
            categoryRepository = categoryRepository,
            transactionRepository = transactionRepository,
            clock = clock,
        )
    }

    val budgetAlertNotifier: BudgetAlertNotifier by lazy { notificationHelper }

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
            dayMarkRepository = dayMarkRepository,
            preferencesRepository = preferencesRepository,
            clock = clock,
            ioDispatcher = ioDispatcher,
        )
    }
}
