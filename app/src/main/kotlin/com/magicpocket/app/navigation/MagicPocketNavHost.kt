package com.magicpocket.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
import com.magicpocket.app.di.PocketDetailViewModelFactory
import com.magicpocket.app.di.PocketsViewModelFactory
import com.magicpocket.app.di.SettingsViewModelFactory
import com.magicpocket.app.feature.entry.EntryRouteArgs
import com.magicpocket.app.feature.entry.EntryScreen
import com.magicpocket.app.feature.entry.EntryViewModel
import com.magicpocket.app.feature.pockets.PocketDetailScreen
import com.magicpocket.app.feature.pockets.PocketDetailViewModel
import com.magicpocket.app.feature.pockets.PocketsScreen
import com.magicpocket.app.feature.pockets.PocketsViewModel
import com.magicpocket.app.feature.settings.AboutLogsScreen
import com.magicpocket.app.feature.settings.AppLockSetupScreen
import com.magicpocket.app.feature.settings.BackupScreen
import com.magicpocket.app.feature.settings.BatteryGuideScreen
import com.magicpocket.app.feature.settings.SettingsScreen
import com.magicpocket.app.feature.settings.SettingsViewModel
import com.magicpocket.app.ui.theme.LocalSemanticColors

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

                PocketsRoute -> {
                    navController.navigate(PocketsRoute) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                is PocketDetailRoute -> {
                    navController.navigate(target) {
                        launchSingleTop = true
                    }
                }
            }
        }
        onDeeplinkConsumed()
    }

    val semanticColors = LocalSemanticColors.current
    val isOnEntry =
        currentDestination == null || currentDestination.hasRoute<EntryRoute>()

    val isEditingEntry =
        currentDestination?.hasRoute<EntryRoute>() == true &&
            backStackEntry?.toRoute<EntryRoute>()?.editTransactionId != null

    val showBottomBar =
        !isQuickAddLockedMode &&
            !isEditingEntry &&
            (
                currentDestination?.hasRoute<EntryRoute>() == true ||
                    currentDestination?.hasRoute<PocketsRoute>() == true
            )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor =
            if (isOnEntry) {
                semanticColors.entryBackground
            } else {
                semanticColors.listBackground
            },
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                MagicPocketBottomBar(
                    isEntrySelected = currentDestination.hasRoute<EntryRoute>(),
                    isPocketsSelected = currentDestination.hasRoute<PocketsRoute>(),
                    onSelectEntry = {
                        navController.navigate(EntryRoute()) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onSelectPockets = {
                        navController.navigate(PocketsRoute) {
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
                                        pocketId = route.pocketId,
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
                            navController.navigate(PocketsRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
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

            composable<PocketsRoute> {
                val vm: PocketsViewModel =
                    viewModel(
                        factory = PocketsViewModelFactory(container = container),
                    )
                PocketsScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onOpenPocketDetail = { pocketId ->
                        navController.navigate(PocketDetailRoute(pocketId = pocketId))
                    },
                )
            }

            composable<PocketDetailRoute> { entry ->
                val route = entry.toRoute<PocketDetailRoute>()
                val vm: PocketDetailViewModel =
                    viewModel(
                        key = "pocket_detail_${route.pocketId}",
                        factory =
                            PocketDetailViewModelFactory(
                                container = container,
                                pocketId = route.pocketId,
                            ),
                    )
                PocketDetailScreen(
                    viewModel = vm,
                    snackbarHostState = snackbarHostState,
                    onNavigateBack = { navController.popBackStack() },
                    onEditTransaction = { txId ->
                        navController.navigate(EntryRoute(editTransactionId = txId))
                    },
                    onRepeatTransaction = { txId ->
                        navController.navigate(EntryRoute(repeatTransactionId = txId))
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
                    onOpenBackup = { navController.navigate(BackupRoute) },
                    onOpenAppLock = { navController.navigate(AppLockSetupRoute) },
                    onOpenBatteryGuide = { navController.navigate(BatteryGuideRoute) },
                    onOpenAboutLogs = { navController.navigate(AboutLogsRoute) },
                    onOpenDogfoodStats = { navController.navigate(DogfoodStatsRoute) },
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
    isPocketsSelected: Boolean,
    onSelectEntry: () -> Unit,
    onSelectPockets: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    val itemColors =
        NavigationBarItemDefaults.colors(
            selectedIconColor = semanticColors.accentBlue,
            selectedTextColor = semanticColors.accentBlue,
            indicatorColor = semanticColors.accentBlueTint,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )

    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier =
                Modifier.windowInsetsPadding(
                    WindowInsets.navigationBars.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                ),
        ) {
            HorizontalDivider(
                thickness = 1.dp,
                color = semanticColors.hairlineBorder,
            )
            NavigationBar(
                modifier = Modifier.height(64.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets(0, 0, 0, 0),
            ) {
                NavigationBarItem(
                    selected = isEntrySelected,
                    onClick = onSelectEntry,
                    colors = itemColors,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_entry),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_entry),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                NavigationBarItem(
                    selected = isPocketsSelected,
                    onClick = onSelectPockets,
                    colors = itemColors,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_pocket_cash),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_pockets),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}
