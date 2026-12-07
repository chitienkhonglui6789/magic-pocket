package com.magicpocket.app.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val PillShape = CircleShape
val KeypadKeyShape = RoundedCornerShape(12.dp)
val CtaShape = RoundedCornerShape(16.dp)
val CardShape = RoundedCornerShape(16.dp)

@Immutable
data class MotionPreferences(
    val animatorDurationScale: Float = 1f,
) {
    val reduceMotion: Boolean
        get() = animatorDurationScale <= 0f

    fun scaleDurationMillis(baseMillis: Int): Int =
        if (reduceMotion) {
            0
        } else {
            (baseMillis * animatorDurationScale).toInt().coerceAtLeast(1)
        }
}

@Immutable
data class HapticPreferences(
    val hapticsEnabled: Boolean = true,
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }
val LocalMotionPreferences = staticCompositionLocalOf { MotionPreferences() }
val LocalHapticPreferences = staticCompositionLocalOf { HapticPreferences() }

@Composable
fun MagicPocketTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            darkTheme -> {
                DarkFallbackColorScheme
            }

            else -> {
                LightFallbackColorScheme
            }
        }

    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors
    var animatorDurationScale by remember(context) {
        mutableFloatStateOf(readAnimatorDurationScale(context))
    }
    DisposableEffect(context) {
        val resolver = context.applicationContext?.contentResolver ?: context.contentResolver
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    animatorDurationScale = readAnimatorDurationScale(context)
                }
            }
        runCatching {
            val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
            resolver.registerContentObserver(uri, false, observer)
        }
        onDispose {
            runCatching {
                resolver.unregisterContentObserver(observer)
            }
        }
    }
    val motionPrefs = remember(animatorDurationScale) { MotionPreferences(animatorDurationScale) }
    val hapticPrefs = remember(hapticsEnabled) { HapticPreferences(hapticsEnabled = hapticsEnabled) }

    CompositionLocalProvider(
        LocalSemanticColors provides semanticColors,
        LocalMotionPreferences provides motionPrefs,
        LocalHapticPreferences provides hapticPrefs,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MagicPocketTypography,
            content = content,
        )
    }
}

private fun readAnimatorDurationScale(context: Context): Float =
    runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }.getOrDefault(1f)
