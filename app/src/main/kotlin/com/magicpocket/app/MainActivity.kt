package com.magicpocket.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.magicpocket.app.di.DogfoodIntents
import com.magicpocket.app.di.EntryLaunchSource
import com.magicpocket.app.navigation.EntryRoute
import com.magicpocket.app.navigation.MagicPocketNavHost
import com.magicpocket.app.navigation.PocketsRoute
import com.magicpocket.app.platform.lock.AppLockGateScreen
import com.magicpocket.app.platform.lock.BiometricHelper
import com.magicpocket.app.ui.theme.MagicPocketTheme
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.DeeplinkDestination
import com.magicpocket.domain.parser.DeeplinkSpecParser
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private val container by lazy {
        (application as MagicPocketApplication).container
    }

    private var splashReady by mutableStateOf(false)
    private var initialPrefsLoaded by mutableStateOf(false)
    private var initialPrefs by mutableStateOf<AppPreferences?>(null)
    private var pendingDeeplinkRoute by mutableStateOf<Any?>(null)
    private var isQuickAddDeeplink by mutableStateOf(false)
    private var lastQuickAddIntentUptimeMs: Long = 0L
    private var latestIntentSeq = 0L
    private var pendingNoticeMessage by mutableStateOf<String?>(null)
    private val initialPrefsReadySignal = CompletableDeferred<Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        splashScreen.setKeepOnScreenCondition { !splashReady }
        container.appLockManager.attachToProcessLifecycle()

        // Warm up database early on IO without contending with post-first-frame work
        lifecycleScope.launch(container.ioDispatcher) {
            runCatching {
                container.database.openHelper.writableDatabase
            }
        }

        // Defer non-critical startup work (shortcuts, WorkManager) after first frame
        lifecycleScope.launch(container.ioDispatcher) {
            initialPrefsReadySignal.await()
            delay(POST_STARTUP_WORK_DELAY_MS)
            runCatching {
                container.shortcutRefreshHook.refreshDynamicShortcuts()
            }
            runCatching {
                container.reminderSchedulerHook.rescheduleAll()
            }
        }

        lifecycleScope.launch {
            val prefsJob =
                launch {
                    val startupResult =
                        withContext(container.ioDispatcher) {
                            val snapshot = container.preferencesRepository.getSnapshot()
                            container.appLockManager.syncOnColdStart(snapshot.lockEnabled)
                            val effectivePrefs =
                                if (snapshot.installedAtMillis == 0L) {
                                    var updated = snapshot
                                    container.preferencesRepository.update { cur ->
                                        if (cur.installedAtMillis == 0L) {
                                            cur.copy(installedAtMillis = container.clock.nowMillis()).also {
                                                updated = it
                                            }
                                        } else {
                                            cur.also { updated = it }
                                        }
                                    }
                                    updated
                                } else {
                                    snapshot
                                }
                            val notice = resolveAndClearPendingStopNotices(effectivePrefs)
                            StartupPrefsResult(
                                prefs = effectivePrefs,
                                noticeMessage = notice,
                            )
                        }

                    if (startupResult.noticeMessage != null) {
                        pendingNoticeMessage = startupResult.noticeMessage
                    }
                    initialPrefs = startupResult.prefs
                    initialPrefsLoaded = true
                    splashReady = true
                    initialPrefsReadySignal.complete(Unit)
                }
            delay(SPLASH_MAX_HOLD_MS)
            if (!splashReady) {
                splashReady = true
            }
            prefsJob.join()
        }

        handleIncomingIntent(intent)

        setContent {
            val prefsOrNull by container.preferencesRepository
                .observe()
                .collectAsStateWithLifecycle(initialValue = null)
            val isLocked by container.appLockController.isLocked.collectAsStateWithLifecycle()
            val prefs = prefsOrNull ?: initialPrefs

            val darkTheme = prefs?.darkModeEnabled ?: false
            LaunchedEffect(darkTheme) {
                val barStyle =
                    if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
            }

            ReportDrawnWhen { initialPrefsLoaded && prefs != null }

            MagicPocketTheme(
                darkTheme = darkTheme,
                hapticsEnabled = prefs?.hapticsEnabled ?: true,
            ) {
                if (!initialPrefsLoaded || prefs == null) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                    )
                } else {
                    LaunchedEffect(prefs.lockEnabled) {
                        applySecureWindowFlag(prefs.lockEnabled)
                    }

                    var previousIsLocked by remember { mutableStateOf<Boolean?>(null) }
                    LaunchedEffect(isLocked) {
                        if (!isLocked) {
                            isQuickAddDeeplink = false
                        } else if (previousIsLocked == false) {
                            val elapsedSinceQuickAdd = SystemClock.uptimeMillis() - lastQuickAddIntentUptimeMs
                            if (lastQuickAddIntentUptimeMs == 0L || elapsedSinceQuickAdd > QUICK_ADD_LOCK_GRACE_MS) {
                                isQuickAddDeeplink = false
                            }
                        }
                        previousIsLocked = isLocked
                    }

                    val showFullLockGate = prefs.lockEnabled && isLocked && !isQuickAddDeeplink
                    val quickAddLockedMode = prefs.lockEnabled && isLocked && isQuickAddDeeplink
                    val canUseBiometric =
                        remember(this@MainActivity) { BiometricHelper.canAuthenticate(this@MainActivity) }
                    val hasPinConfigured = !prefs.pinHash.isNullOrEmpty() && !prefs.pinSalt.isNullOrEmpty()
                    var pinFocusTrigger by remember { mutableIntStateOf(0) }

                    LaunchedEffect(showFullLockGate) {
                        if (!showFullLockGate) {
                            pinFocusTrigger = 0
                        }
                    }

                    LaunchedEffect(showFullLockGate, canUseBiometric) {
                        if (showFullLockGate && canUseBiometric) {
                            BiometricHelper.authenticate(
                                activity = this@MainActivity,
                                onSucceeded = { container.appLockController.onUserUnlocked() },
                                onUsePinFallback = { pinFocusTrigger++ },
                            )
                        }
                    }

                    if (showFullLockGate) {
                        AppLockGateScreen(
                            canUseBiometric = canUseBiometric,
                            hasPinConfigured = hasPinConfigured,
                            pinFocusTrigger = pinFocusTrigger,
                            onRequestBiometric = {
                                if (canUseBiometric) {
                                    BiometricHelper.authenticate(
                                        activity = this@MainActivity,
                                        onSucceeded = { container.appLockController.onUserUnlocked() },
                                        onUsePinFallback = { pinFocusTrigger++ },
                                    )
                                }
                            },
                            onVerifyPin = { pin -> container.appLockManager.verifyPinAndUnlock(pin) },
                            onOpenQuickAddLockedMode = {
                                lastQuickAddIntentUptimeMs = SystemClock.uptimeMillis()
                                isQuickAddDeeplink = true
                                pendingDeeplinkRoute = EntryRoute()
                            },
                        )
                    } else {
                        MagicPocketNavHost(
                            container = container,
                            pendingDeeplinkRoute = pendingDeeplinkRoute,
                            onDeeplinkConsumed = { pendingDeeplinkRoute = null },
                            isQuickAddLockedMode = quickAddLockedMode,
                            pendingNoticeMessage = pendingNoticeMessage,
                            onNoticeShown = { pendingNoticeMessage = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val seq = ++latestIntentSeq
        val rawUri = intent?.dataString
        if (rawUri == null) {
            container.dogfoodTelemetryHook.setActiveLaunchSource(EntryLaunchSource.APP)
            isQuickAddDeeplink = false
            lastQuickAddIntentUptimeMs = 0L
            return
        }

        val parsedUri = runCatching { java.net.URI(rawUri.trim()) }.getOrNull()
        val isSupportedDeeplink =
            parsedUri?.scheme.equals(DeeplinkSpecParser.DEEPLINK_SCHEME, ignoreCase = true) &&
                parsedUri?.host?.lowercase() in SUPPORTED_DEEPLINK_HOSTS
        if (!isSupportedDeeplink) {
            container.dogfoodTelemetryHook.setActiveLaunchSource(EntryLaunchSource.APP)
            isQuickAddDeeplink = false
            lastQuickAddIntentUptimeMs = 0L
            return
        }

        if (parsedUri?.host.equals("add", ignoreCase = true)) {
            val extraSource = intent.getStringExtra(DogfoodIntents.EXTRA_ENTRY_SOURCE)
            val resolvedSource =
                if (extraSource != null) {
                    EntryLaunchSource.fromWire(extraSource)
                } else {
                    EntryLaunchSource.SHORTCUT
                }
            container.dogfoodTelemetryHook.setActiveLaunchSource(resolvedSource)
            lastQuickAddIntentUptimeMs = SystemClock.uptimeMillis()
            isQuickAddDeeplink = true
        } else {
            container.dogfoodTelemetryHook.setActiveLaunchSource(EntryLaunchSource.APP)
            isQuickAddDeeplink = false
            lastQuickAddIntentUptimeMs = 0L
        }

        lifecycleScope.launch {
            val destination =
                withContext(container.ioDispatcher) {
                    val pockets = container.pocketRepository.observeActiveWithBalances().first()
                    val today = TimeBounds.todayDate(container.clock)
                    val validPocketIds = pockets.map { it.pocket.id }.toSet()

                    DeeplinkSpecParser.parse(
                        rawUri = rawUri,
                        today = today,
                        validPocketIds = validPocketIds,
                    )
                }

            if (seq != latestIntentSeq) return@launch

            when (destination) {
                is DeeplinkDestination.Add -> {
                    isQuickAddDeeplink = true
                    val prefill = destination.prefill
                    val typeParam =
                        when (prefill.type) {
                            TransactionType.INCOME -> "income"
                            TransactionType.EXPENSE -> "expense"
                            else -> null
                        }
                    pendingDeeplinkRoute =
                        EntryRoute(
                            type = typeParam,
                            amountVnd = prefill.amount?.amountVnd,
                            pocketId = prefill.pocketId,
                            dateEpochDay = prefill.date.toEpochDay(),
                            note = prefill.note,
                        )
                }

                DeeplinkDestination.Pockets -> {
                    isQuickAddDeeplink = false
                    pendingDeeplinkRoute = PocketsRoute
                }

                null -> {
                    Unit
                }
            }
        }
    }

    private suspend fun resolveAndClearPendingStopNotices(prefs: AppPreferences): String? {
        if (!prefs.reminderStoppedNoticePending) return null
        val message = getString(R.string.notice_reminder_auto_stopped)
        container.preferencesRepository.update { current ->
            current.copy(reminderStoppedNoticePending = false)
        }
        return message
    }

    private fun applySecureWindowFlag(lockEnabled: Boolean) {
        if (lockEnabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private data class StartupPrefsResult(
        val prefs: AppPreferences,
        val noticeMessage: String?,
    )

    companion object {
        private const val SPLASH_MAX_HOLD_MS = 300L
        private const val POST_STARTUP_WORK_DELAY_MS = 500L
        private const val QUICK_ADD_LOCK_GRACE_MS = 1_500L
        private val SUPPORTED_DEEPLINK_HOSTS = setOf("add", "pockets")
    }
}
