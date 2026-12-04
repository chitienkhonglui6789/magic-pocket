package com.magicpocket.app.navigation

import kotlinx.serialization.Serializable

@Serializable
data class EntryRoute(
    val type: String? = null,
    val amountVnd: Long? = null,
    val categoryId: Long? = null,
    val pocketId: Long? = null,
    val toPocketId: Long? = null,
    val dateEpochDay: Long? = null,
    val note: String? = null,
    val editTransactionId: Long? = null,
    val repeatTransactionId: Long? = null,
)

@Serializable
data class HistoryRoute(
    val categoryId: Long? = null,
    val uncategorizedOnly: Boolean = false,
    val startMillis: Long? = null,
    val endMillis: Long? = null,
    val sortByAmountDesc: Boolean = false,
)

@Serializable
data class StatsRoute(
    val openRecap: Boolean = false,
)

@Serializable
data object QuickCategorizeRoute

@Serializable
data object PocketsRoute

@Serializable
data object SettingsRoute

@Serializable
data object CategoriesRoute

@Serializable
data object BackupRoute

@Serializable
data object BatteryGuideRoute

@Serializable
data object AboutLogsRoute

@Serializable
data object AppLockSetupRoute

@Serializable
data object DogfoodStatsRoute
