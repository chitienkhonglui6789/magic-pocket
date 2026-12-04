package com.magicpocket.app.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.magicpocket.app.R
import com.magicpocket.app.di.AppContainer
import com.magicpocket.app.di.DogfoodTelemetryBridge
import com.magicpocket.app.di.EntryViewModelFactory
import com.magicpocket.app.di.HistoryViewModelFactory
import com.magicpocket.app.di.PocketsViewModelFactory
import com.magicpocket.app.di.SettingsViewModelFactory
import com.magicpocket.app.di.StatsViewModelFactory
import com.magicpocket.app.feature.entry.EntryRouteArgs
import com.magicpocket.app.feature.entry.EntryScreen
import com.magicpocket.app.feature.entry.EntryViewModel
import com.magicpocket.app.feature.history.HistoryRouteArgs
import com.magicpocket.app.feature.history.HistoryScreen
import com.magicpocket.app.feature.history.HistoryViewModel
import com.magicpocket.app.feature.pockets.PocketsScreen
import com.magicpocket.app.feature.pockets.PocketsViewModel
import com.magicpocket.app.feature.settings.AboutLogsScreen
import com.magicpocket.app.feature.settings.AppLockSetupScreen
import com.magicpocket.app.feature.settings.BackupScreen
import com.magicpocket.app.feature.settings.BatteryGuideScreen
import com.magicpocket.app.feature.settings.CategoriesScreen
import com.magicpocket.app.feature.settings.SettingsScreen
import com.magicpocket.app.feature.settings.SettingsViewModel
import com.magicpocket.app.feature.stats.StatsScreen
import com.magicpocket.app.feature.stats.StatsViewModel

@Composable
fun MagicPocketNavHost(
    container: AppContainer,
    pendingDeeplinkRoute: Any?,
    onDeeplinkConsumed: () -> Unit,
    isQuickAddLockedMode: Boolean,
    pendingNoticeMessage: String?,
    onNoticeShown: () -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    LaunchedEffect(pendingNoticeMessage) {
        if (!pendingNoticeMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(pendingNoticeMessage)
            onNoticeShown()
        }
    }

    LaunchedEffect(isQuickAddLockedMode, currentDestination) {
        if (isQuickAddLockedMode && currentDestination != null) {
            val isOnNonEditEntry =
                currentDestination.hasRoute<EntryRoute>() &&
                    backStackEntry?.toRoute<EntryRoute>()?.editTransactionId == null
            if (!isOnNonEditEntry) {
                navController.navigate(EntryRoute()) {
                    popUpTo(navController.graph.id) {
                        inclusive = true
                    }
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(pendingDeeplinkRoute, isQuickAddLockedMode) {
        val target = pendingDeeplinkRoute ?: return@LaunchedEffect
        if (isQuickAddLockedMode) {
            if (target is EntryRoute) {
                navController.navigate(target) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        inclusive = true
                    }
                    launchSingleTop = true
                }
            }
        } else {
            when (target) {
                is EntryRoute -> {
                    navController.navigate(target) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = true
                        }
                        launchSingleTop = true
                    }
                }

                is StatsRoute, is QuickCategorizeRoute, is HistoryRoute -> {
                    navController.navigate(target) {
                        launchSingleTop = true
                    }
                }
            }
        }
        onDeeplinkConsumed()
    }

    val isEditingEntry =
        currentDestination?.hasRoute<EntryRoute>() == true &&
            backStackEntry?.toRoute<EntryRoute>()?.editTransactionId != null

    val showBottomBar =
        !isQuickAddLockedMode &&
            !isEditingEntry &&
            (
                currentDestination?.hasRoute<EntryRoute>() == true ||
                    currentDestination?.hasRoute<HistoryRoute>() == true ||
                    currentDestination?.hasRoute<StatsRoute>() == true
            )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                MagicPocketBottomBar(
                    isEntrySelected = currentDestination.hasRoute<EntryRoute>(),
                    isHistorySelected = currentDestination.hasRoute<HistoryRoute>(),
                    isStatsSelected = currentDestination.hasRoute<StatsRoute>(),
                    onSelectEntry = {
                        navController.navigate(EntryRoute()) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onSelectHistory = {
                        navController.navigate(HistoryRoute()) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onSelectStats = {
                        navController.navigate(StatsRoute()) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = EntryRoute(),
            modifier = Modifier.padding(innerPadding),
        ) {
            composable<EntryRoute> { entry ->
                val route = entry.toRoute<EntryRoute>()
                val vm: EntryViewModel =
                    viewModel(
                        key = "entry_${route.hashCode()}",
                        factory =
                            EntryViewModelFactory(
                                container = container,
                                args =
                                    EntryRouteArgs(
                                        type = route.type,
                                        amountVnd = route.amountVnd,
                                        categoryId = route.categoryId,
                                        pocketId = route.pocketId,
                                        toPocketId = route.toPocketId,
                                        dateEpochDay = route.dateEpochDay,
                                        note = route.note,
                                        editTransactionId = route.editTransactionId,
                                        repeatTransactionId = route.repeatTransactionId,
                                    ),
                                isQuickAddLockedMode = isQuickAddLockedMode,
                            ),
                    )
                LaunchedEffect(vm, isQuickAddLockedMode) {
                    vm.setQuickAddLockedMode(isQuickAddLockedMode)
                }
                EntryScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onOpenSettings = {
                        if (!isQuickAddLockedMode) {
                            navController.navigate(SettingsRoute)
                        }
                    },
                    onOpenPockets = {
                        if (!isQuickAddLockedMode) {
                            navController.navigate(PocketsRoute)
                        }
                    },
                    onNavigateToHistory = {
                        if (!isQuickAddLockedMode) {
                            navController.navigate(HistoryRoute()) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                            }
                        }
                    },
                    onNavigateBack = { navController.popBackStack() },
                    onEditTransaction = { txId ->
                        if (!isQuickAddLockedMode) {
                            navController.navigate(EntryRoute(editTransactionId = txId))
                        }
                    },
                )
            }

            composable<HistoryRoute> { entry ->
                val route = entry.toRoute<HistoryRoute>()
                val vm: HistoryViewModel =
                    viewModel(
                        key = "history_${route.hashCode()}",
                        factory =
                            HistoryViewModelFactory(
                                container = container,
                                args =
                                    HistoryRouteArgs(
                                        categoryId = route.categoryId,
                                        uncategorizedOnly = route.uncategorizedOnly,
                                        startMillis = route.startMillis,
                                        endMillis = route.endMillis,
                                        sortByAmountDesc = route.sortByAmountDesc,
                                    ),
                                openQuickCategorizeImmediately = false,
                            ),
                    )
                HistoryScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onEditTransaction = { txId ->
                        navController.navigate(EntryRoute(editTransactionId = txId))
                    },
                    onRepeatTransaction = { txId ->
                        navController.navigate(EntryRoute(repeatTransactionId = txId))
                    },
                )
            }

            composable<QuickCategorizeRoute> {
                val vm: HistoryViewModel =
                    viewModel(
                        key = "quick_categorize",
                        factory =
                            HistoryViewModelFactory(
                                container = container,
                                args = HistoryRouteArgs(uncategorizedOnly = true),
                                openQuickCategorizeImmediately = true,
                            ),
                    )
                HistoryScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onEditTransaction = { txId ->
                        navController.navigate(EntryRoute(editTransactionId = txId))
                    },
                    onRepeatTransaction = { txId ->
                        navController.navigate(EntryRoute(repeatTransactionId = txId))
                    },
                )
            }

            composable<PocketsRoute> {
                val vm: PocketsViewModel =
                    viewModel(
                        factory = PocketsViewModelFactory(container = container),
                    )
                PocketsScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable<StatsRoute> { entry ->
                val route = entry.toRoute<StatsRoute>()
                val vm: StatsViewModel =
                    viewModel(
                        key = "stats_${route.openRecap}",
                        factory =
                            StatsViewModelFactory(
                                container = container,
                                openRecapImmediately = route.openRecap,
                            ),
                    )
                StatsScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    openRecapInitially = route.openRecap,
                    onOpenCategoryHistory = { categoryId, uncategorizedOnly, startMillis, endMillis ->
                        navController.navigate(
                            HistoryRoute(
                                categoryId = categoryId,
                                uncategorizedOnly = uncategorizedOnly,
                                startMillis = startMillis,
                                endMillis = endMillis,
                            ),
                        )
                    },
                    onOpenMonthHistory = { startMillis, endMillis ->
                        navController.navigate(
                            HistoryRoute(
                                startMillis = startMillis,
                                endMillis = endMillis,
                                sortByAmountDesc = true,
                            ),
                        )
                    },
                    onAddForDate = { epochDay ->
                        navController.navigate(EntryRoute(dateEpochDay = epochDay))
                    },
                    onNavigateToQuickCategorize = {
                        navController.navigate(QuickCategorizeRoute)
                    },
                    onNavigateToPockets = {
                        navController.navigate(PocketsRoute)
                    },
                    onNavigateToBackup = {
                        navController.navigate(BackupRoute)
                    },
                )
            }

            composable<SettingsRoute> {
                val vm: SettingsViewModel =
                    viewModel(
                        factory = SettingsViewModelFactory(container = container),
                    )
                SettingsScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPockets = { navController.navigate(PocketsRoute) },
                    onOpenCategories = { navController.navigate(CategoriesRoute) },
                    onOpenBackup = { navController.navigate(BackupRoute) },
                    onOpenAppLock = { navController.navigate(AppLockSetupRoute) },
                    onOpenBatteryGuide = { navController.navigate(BatteryGuideRoute) },
                    onOpenAboutLogs = { navController.navigate(AboutLogsRoute) },
                    onOpenDogfoodStats = { navController.navigate(DogfoodStatsRoute) },
                )
            }

            composable<CategoriesRoute> {
                val vm: SettingsViewModel =
                    viewModel(
                        factory = SettingsViewModelFactory(container = container),
                    )
                CategoriesScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable<BackupRoute> {
                val vm: SettingsViewModel =
                    viewModel(
                        factory = SettingsViewModelFactory(container = container),
                    )
                BackupScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable<BatteryGuideRoute> {
                BatteryGuideScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable<AboutLogsRoute> {
                val vm: SettingsViewModel =
                    viewModel(
                        factory = SettingsViewModelFactory(container = container),
                    )
                AboutLogsScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable<AppLockSetupRoute> {
                val vm: SettingsViewModel =
                    viewModel(
                        factory = SettingsViewModelFactory(container = container),
                    )
                AppLockSetupScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable<DogfoodStatsRoute> {
                DogfoodTelemetryBridge.Content(
                    container = container,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }
}

@Composable
private fun MagicPocketBottomBar(
    isEntrySelected: Boolean,
    isHistorySelected: Boolean,
    isStatsSelected: Boolean,
    onSelectEntry: () -> Unit,
    onSelectHistory: () -> Unit,
    onSelectStats: () -> Unit,
) {
    NavigationBar {
        NavigationBarItem(
            selected = isEntrySelected,
            onClick = onSelectEntry,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_entry),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            },
            label = { Text(stringResource(R.string.nav_entry)) },
        )
        NavigationBarItem(
            selected = isHistorySelected,
            onClick = onSelectHistory,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_history),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            },
            label = { Text(stringResource(R.string.nav_history)) },
        )
        NavigationBarItem(
            selected = isStatsSelected,
            onClick = onSelectStats,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_overview),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            },
            label = { Text(stringResource(R.string.nav_overview)) },
        )
    }
}
