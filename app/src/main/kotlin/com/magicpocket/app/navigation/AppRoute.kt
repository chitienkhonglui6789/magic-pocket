package com.magicpocket.app.navigation

import kotlinx.serialization.Serializable

@Serializable
data class EntryRoute(
    val type: String? = null,
    val amountVnd: Long? = null,
    val pocketId: Long? = null,
    val dateEpochDay: Long? = null,
    val note: String? = null,
    val editTransactionId: Long? = null,
    val repeatTransactionId: Long? = null,
)

@Serializable
data object PocketsRoute

@Serializable
data class PocketDetailRoute(
    val pocketId: Long,
)

@Serializable
data object SettingsRoute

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
