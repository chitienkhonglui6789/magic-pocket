package com.magicpocket.app.ui.components

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.magicpocket.app.ui.theme.LocalHapticPreferences

enum class AppHapticType {
    KEY_TAP,
    CONFIRM_SAVE,
    UNDO,
    REJECT,
}

class AppHapticPerformer(
    private val view: View,
    private val appHapticsEnabled: Boolean,
    private val systemHapticEnabled: () -> Boolean = { SystemHapticCache.isEnabled },
) {
    fun perform(type: AppHapticType) {
        if (!appHapticsEnabled || !systemHapticEnabled()) return
        val constant =
            when (type) {
                AppHapticType.KEY_TAP -> {
                    HapticFeedbackConstants.KEYBOARD_TAP
                }

                AppHapticType.CONFIRM_SAVE -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        HapticFeedbackConstants.CONFIRM
                    } else {
                        HapticFeedbackConstants.VIRTUAL_KEY
                    }
                }

                AppHapticType.UNDO -> {
                    HapticFeedbackConstants.CONTEXT_CLICK
                }

                AppHapticType.REJECT -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        HapticFeedbackConstants.REJECT
                    } else {
                        HapticFeedbackConstants.LONG_PRESS
                    }
                }
            }
        view.performHapticFeedback(constant)
    }
}

private object SystemHapticCache {
    private val lock = Any()
    private var refCount = 0
    private var observer: ContentObserver? = null

    @Volatile
    var isEnabled: Boolean = true
        private set

    fun acquire(appContext: Context) {
        synchronized(lock) {
            if (refCount == 0) {
                isEnabled = readSystemHapticEnabled(appContext)
                runCatching {
                    val uri = Settings.System.getUriFor(Settings.System.HAPTIC_FEEDBACK_ENABLED)
                    val contentObserver =
                        object : ContentObserver(Handler(Looper.getMainLooper())) {
                            override fun onChange(selfChange: Boolean) {
                                isEnabled = readSystemHapticEnabled(appContext)
                            }
                        }
                    appContext.contentResolver.registerContentObserver(uri, false, contentObserver)
                    observer = contentObserver
                }
            }
            refCount++
        }
    }

    fun release(appContext: Context) {
        synchronized(lock) {
            if (refCount <= 0) return
            refCount--
            if (refCount == 0) {
                val registered = observer
                observer = null
                if (registered != null) {
                    runCatching {
                        appContext.contentResolver.unregisterContentObserver(registered)
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readSystemHapticEnabled(appContext: Context): Boolean =
        runCatching {
            Settings.System.getInt(
                appContext.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1,
            ) == 1
        }.getOrDefault(true)
}

@Composable
fun rememberAppHapticPerformer(): AppHapticPerformer {
    val view = LocalView.current
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext ?: context }
    val hapticsEnabled = LocalHapticPreferences.current.hapticsEnabled

    DisposableEffect(appContext) {
        SystemHapticCache.acquire(appContext)
        onDispose {
            SystemHapticCache.release(appContext)
        }
    }

    return remember(view, hapticsEnabled) {
        AppHapticPerformer(view, hapticsEnabled)
    }
}

object SaveSoundPlayer {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeGenerator: ToneGenerator? = null

    fun playIfEnabled(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            activeGenerator?.release()
            val generator = ToneGenerator(AudioManager.STREAM_SYSTEM, 35)
            activeGenerator = generator
            generator.startTone(ToneGenerator.TONE_PROP_ACK, 65)
            mainHandler.removeCallbacksAndMessages(null)
            mainHandler.postDelayed({
                runCatching {
                    if (activeGenerator === generator) {
                        activeGenerator = null
                    }
                    generator.release()
                }
            }, TONE_RELEASE_DELAY_MS)
        }
    }

    private const val TONE_RELEASE_DELAY_MS = 150L
}
