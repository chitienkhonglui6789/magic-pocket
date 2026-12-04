package com.magicpocket.app.di

import com.magicpocket.domain.model.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface WidgetRefreshHook {
    suspend fun refresh()
}

interface ShortcutRefreshHook {
    suspend fun refreshDynamicShortcuts()
}

interface BudgetAlertNotifier {
    fun notifyBudgetThreshold(
        thresholdPercent: Int,
        spent: Money,
        budget: Money,
    )
}

interface ReminderSchedulerHook {
    suspend fun rescheduleAll()
}

interface AppLockController {
    val isLocked: StateFlow<Boolean>

    fun onUserUnlocked()

    fun lockNow()
}

object NoOpWidgetRefreshHook : WidgetRefreshHook {
    override suspend fun refresh() = Unit
}

object NoOpShortcutRefreshHook : ShortcutRefreshHook {
    override suspend fun refreshDynamicShortcuts() = Unit
}

object NoOpBudgetAlertNotifier : BudgetAlertNotifier {
    override fun notifyBudgetThreshold(
        thresholdPercent: Int,
        spent: Money,
        budget: Money,
    ) = Unit
}

object NoOpReminderSchedulerHook : ReminderSchedulerHook {
    override suspend fun rescheduleAll() = Unit
}

class DefaultAppLockController : AppLockController {
    private val _isLocked = MutableStateFlow(false)
    override val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    override fun onUserUnlocked() {
        _isLocked.value = false
    }

    override fun lockNow() {
        _isLocked.value = true
    }
}
