package com.magicpocket.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.LocalMotionPreferences
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.MoneyFormatter
import kotlin.math.roundToInt

@Composable
fun AmountDisplay(
    expression: String,
    unit: AmountUnit,
    parseResult: AmountParseResult,
    showFirstRunPlaceholder: Boolean,
    showUnusualWarning: Boolean,
    postSaveSubline: UiText?,
    onToggleUnit: () -> Unit,
    modifier: Modifier = Modifier,
    saveSuccessNonce: Int = 0,
    lastSavedAnimationText: String? = null,
) {
    val semanticColors = LocalSemanticColors.current
    val motion = LocalMotionPreferences.current
    val haptic = rememberAppHapticPerformer()
    val slideProgress = remember { Animatable(1f) }

    LaunchedEffect(saveSuccessNonce) {
        if (saveSuccessNonce > 0 && !motion.reduceMotion && !lastSavedAnimationText.isNullOrEmpty()) {
            slideProgress.snapTo(0f)
            slideProgress.animateTo(
                targetValue = 1f,
                animationSpec =
                    tween(
                        durationMillis = motion.scaleDurationMillis(240),
                        easing = FastOutSlowInEasing,
                    ),
            )
        }
    }

    val validMoney: Money? = (parseResult as? AmountParseResult.Valid)?.amount
    val realValueText =
        when {
            validMoney != null -> {
                stringResource(R.string.amount_equals_format, MoneyFormatter.formatFull(validMoney))
            }

            expression.isEmpty() -> {
                stringResource(R.string.amount_zero_display)
            }

            parseResult is AmountParseResult.NonPositive -> {
                stringResource(
                    R.string.amount_equals_format,
                    MoneyFormatter.formatFull(Money(parseResult.computedVnd)),
                )
            }

            else -> {
                stringResource(R.string.amount_zero_display)
            }
        }

    val speechDescription =
        if (validMoney != null) {
            stringResource(
                R.string.cd_amount_speech_format,
                MoneyFormatter.formatVietnameseWords(validMoney),
            )
        } else {
            realValueText
        }

    val errorUiText: UiText? =
        when (parseResult) {
            is AmountParseResult.NonPositive -> {
                if (expression.isNotEmpty()) UiText.StringResource(R.string.amount_error_non_positive) else null
            }

            is AmountParseResult.ExceedsCap -> {
                UiText.StringResource(R.string.amount_error_exceeds_cap)
            }

            is AmountParseResult.InvalidSyntax -> {
                if (expression.isNotEmpty() && !isIncompleteDecimalTail(expression)) {
                    UiText.StringResource(R.string.amount_error_invalid_syntax)
                } else {
                    null
                }
            }

            is AmountParseResult.Empty, is AmountParseResult.Valid -> {
                null
            }
        }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (expression.isEmpty()) {
                    val placeholder =
                        when {
                            showFirstRunPlaceholder && unit == AmountUnit.K -> {
                                stringResource(R.string.amount_placeholder_first_run)
                            }

                            showFirstRunPlaceholder && unit == AmountUnit.D -> {
                                stringResource(R.string.amount_placeholder_first_run_d)
                            }

                            else -> {
                                stringResource(R.string.amount_placeholder_zero)
                            }
                        }
                    Text(
                        text = placeholder,
                        style =
                            if (showFirstRunPlaceholder) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.displayLarge
                            },
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                } else {
                    Text(
                        text = expression,
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                val unitLabel =
                    if (unit == AmountUnit.K) {
                        stringResource(R.string.unit_thousand_chip)
                    } else {
                        stringResource(R.string.unit_dong_chip)
                    }
                val switchUnitCd = stringResource(R.string.cd_switch_unit)
                val unitChipCd = stringResource(R.string.cd_unit_chip_format, unitLabel, switchUnitCd)
                Surface(
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToggleUnit()
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .semantics { contentDescription = unitChipCd },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = unitLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = realValueText,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color =
                    if (validMoney != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier =
                    Modifier.semantics {
                        contentDescription = speechDescription
                    },
            )

            AnimatedVisibility(
                visible = errorUiText != null || showUnusualWarning || postSaveSubline != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val subText =
                    when {
                        errorUiText != null -> errorUiText.asString()
                        showUnusualWarning -> stringResource(R.string.amount_unusual_warning)
                        postSaveSubline != null -> postSaveSubline.asString()
                        else -> ""
                    }
                val subColor =
                    when {
                        errorUiText != null -> MaterialTheme.colorScheme.error
                        showUnusualWarning -> semanticColors.warningNeutral
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        if (slideProgress.value < 1f && !lastSavedAnimationText.isNullOrEmpty()) {
            val progress = slideProgress.value
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier =
                    Modifier
                        .offset {
                            IntOffset(
                                x = 0,
                                y = (-48.dp.toPx() * progress).roundToInt(),
                            )
                        }.alpha((1f - progress).coerceIn(0f, 1f)),
            ) {
                Text(
                    text = lastSavedAnimationText,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

private fun isIncompleteDecimalTail(expression: String): Boolean {
    if (!expression.endsWith('.')) return false
    val withoutTrailingDot = expression.dropLast(1)
    if (withoutTrailingDot.isEmpty()) return false
    return withoutTrailingDot.last().isDigit()
}
