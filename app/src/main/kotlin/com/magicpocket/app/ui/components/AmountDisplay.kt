package com.magicpocket.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.CtaShape
import com.magicpocket.app.ui.theme.LocalMotionPreferences
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.app.ui.theme.PillShape
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.MoneyFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AmountDisplay(
    rawAmount: String,
    parseResult: AmountParseResult,
    selectedType: TransactionType?,
    unit: AmountUnit,
    showFirstRunPlaceholder: Boolean,
    isQuickAddLockedMode: Boolean,
    postSaveSubline: UiText?,
    lastSavedDisplay: LastSavedDisplay,
    onToggleUnit: () -> Unit,
    onUndoLastTransaction: (Transaction) -> Unit,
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
    val speechDescription =
        when {
            validMoney != null -> {
                val words = MoneyFormatter.formatVietnameseWords(validMoney)
                when (selectedType) {
                    TransactionType.EXPENSE -> stringResource(R.string.cd_amount_expense_speech_format, words)
                    TransactionType.INCOME -> stringResource(R.string.cd_amount_income_speech_format, words)
                    else -> stringResource(R.string.cd_amount_speech_format, words)
                }
            }

            rawAmount.isEmpty() -> {
                stringResource(
                    R.string.cd_amount_speech_format,
                    MoneyFormatter.formatVietnameseWords(Money.ZERO),
                )
            }

            else -> {
                rawAmount
            }
        }

    val validationErrorRes: Int? =
        when (parseResult) {
            is AmountParseResult.NonPositive -> {
                if (rawAmount.isNotEmpty()) R.string.amount_error_non_positive else null
            }

            is AmountParseResult.ExceedsCap -> {
                R.string.amount_error_exceeds_cap
            }

            is AmountParseResult.InvalidSyntax -> {
                if (rawAmount.isNotEmpty()) R.string.amount_error_invalid_syntax else null
            }

            is AmountParseResult.Empty, is AmountParseResult.Valid -> {
                null
            }
        }

    val signPrefix =
        when (selectedType) {
            TransactionType.EXPENSE -> "−"
            TransactionType.INCOME -> "+"
            else -> ""
        }

    val signedAccentColor =
        when (selectedType) {
            TransactionType.EXPENSE -> semanticColors.expense
            TransactionType.INCOME -> semanticColors.income
            else -> MaterialTheme.colorScheme.onSurface
        }

    val unitChipLabel =
        when (unit) {
            AmountUnit.K -> stringResource(R.string.unit_thousand_chip)
            AmountUnit.D -> stringResource(R.string.unit_dong_chip)
        }
    val unitChipCd =
        stringResource(
            R.string.cd_unit_chip_format,
            unitChipLabel,
            stringResource(R.string.cd_switch_unit),
        )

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
            // Main Amount + Unit Chip
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Row(
                    modifier =
                        Modifier
                            .align(Alignment.CenterVertically)
                            .semantics(mergeDescendants = true) {
                                contentDescription = speechDescription
                            },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when {
                        rawAmount.isEmpty() && selectedType == null && showFirstRunPlaceholder -> {
                            val placeholderRes =
                                when (unit) {
                                    AmountUnit.K -> R.string.amount_placeholder_first_run
                                    AmountUnit.D -> R.string.amount_placeholder_first_run_d
                                }
                            Text(
                                text = stringResource(placeholderRes),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        rawAmount.isEmpty() -> {
                            val mutedSignColor =
                                if (selectedType != null) {
                                    signedAccentColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                }
                            if (signPrefix.isNotEmpty()) {
                                Text(
                                    text = signPrefix,
                                    style = MaterialTheme.typography.displayLarge,
                                    color = mutedSignColor,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = stringResource(R.string.amount_placeholder_zero),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                maxLines = 1,
                            )
                        }

                        else -> {
                            if (signPrefix.isNotEmpty()) {
                                Text(
                                    text = signPrefix,
                                    style = MaterialTheme.typography.displayLarge,
                                    color = signedAccentColor,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = rawAmount,
                                style = MaterialTheme.typography.displayLarge,
                                color = signedAccentColor,
                                maxLines = 1,
                                overflow = TextOverflow.StartEllipsis,
                            )
                        }
                    }
                }

                // Unit Chip (× nghìn / × đồng)
                Surface(
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToggleUnit()
                    },
                    shape = PillShape,
                    color = semanticColors.surfaceSecondary,
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                    modifier =
                        Modifier
                            .align(Alignment.CenterVertically)
                            .defaultMinSize(minHeight = 40.dp)
                            .semantics { contentDescription = unitChipCd },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = unitChipLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Real-value line (= −25.000 ₫ / = +500.000 ₫ / = 25.000 ₫ / = 0 ₫)
            val realValueText =
                if (validMoney != null) {
                    val formatted = MoneyFormatter.formatFull(validMoney)
                    val signedFormatted =
                        when (selectedType) {
                            TransactionType.EXPENSE -> "−$formatted"
                            TransactionType.INCOME -> "+$formatted"
                            else -> formatted
                        }
                    stringResource(R.string.amount_equals_format, signedFormatted)
                } else {
                    stringResource(R.string.amount_zero_display)
                }

            val realValueColor =
                if (validMoney != null && selectedType != null) {
                    signedAccentColor
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

            Text(
                text = realValueText,
                style =
                    MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                color = realValueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Single-line subline (Validation Error / Neutral-sign Hint / Post-save Confirmation)
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val lockedSessionTxn =
                    if (isQuickAddLockedMode && rawAmount.isEmpty() && selectedType == null) {
                        (lastSavedDisplay as? LastSavedDisplay.TransactionSaved)?.transaction
                    } else {
                        null
                    }
                val undoablePostSaveTxn = (lastSavedDisplay as? LastSavedDisplay.TransactionSaved)?.transaction

                when {
                    validationErrorRes != null -> {
                        Text(
                            text = stringResource(validationErrorRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    postSaveSubline != null -> {
                        PostSaveFeedbackSubline(
                            savedText = postSaveSubline.asString(),
                            undoTransaction = undoablePostSaveTxn,
                            onUndo = { tx ->
                                haptic.perform(AppHapticType.UNDO)
                                onUndoLastTransaction(tx)
                            },
                        )
                    }

                    lockedSessionTxn != null -> {
                        val absMoney = Money(abs(lockedSessionTxn.amount.amountVnd))
                        val lockedPrefix =
                            when (lockedSessionTxn.type) {
                                TransactionType.EXPENSE -> "−"
                                TransactionType.INCOME -> "+"
                                TransactionType.ADJUSTMENT -> if (lockedSessionTxn.amount.isPositive) "+" else "−"
                            }
                        PostSaveFeedbackSubline(
                            savedText =
                                stringResource(
                                    R.string.entry_subline_saved_format,
                                    lockedPrefix + MoneyFormatter.formatFull(absMoney),
                                ),
                            undoTransaction = lockedSessionTxn,
                            onUndo = { tx ->
                                haptic.perform(AppHapticType.UNDO)
                                onUndoLastTransaction(tx)
                            },
                        )
                    }

                    parseResult is AmountParseResult.Valid && selectedType == null -> {
                        Text(
                            text = stringResource(R.string.entry_hint_select_sign),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = semanticColors.accentBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    rawAmount.isEmpty() && selectedType != null -> {
                        Text(
                            text = stringResource(R.string.entry_hint_enter_amount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (slideProgress.value < 1f && !lastSavedAnimationText.isNullOrEmpty()) {
            val progress = slideProgress.value
            val animIsIncome = lastSavedAnimationText.startsWith("+")
            val animIsExpense = lastSavedAnimationText.startsWith("−") || lastSavedAnimationText.startsWith("-")
            val animContainer =
                when {
                    animIsIncome -> semanticColors.incomeTint
                    animIsExpense -> semanticColors.expenseTint
                    else -> semanticColors.accentBlueTint
                }
            val animBorder =
                when {
                    animIsIncome -> semanticColors.incomeBorder
                    animIsExpense -> semanticColors.expenseBorder
                    else -> semanticColors.accentBlueBorder
                }
            val animContent =
                when {
                    animIsIncome -> semanticColors.income
                    animIsExpense -> semanticColors.expense
                    else -> semanticColors.accentBlue
                }
            Surface(
                shape = CtaShape,
                color = animContainer,
                border = BorderStroke(1.dp, animBorder),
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
                    color = animContent,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun PostSaveFeedbackSubline(
    savedText: String,
    undoTransaction: Transaction?,
    onUndo: (Transaction) -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = savedText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (undoTransaction != null) {
            Text(
                text = " · ",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.entry_subline_undo),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = semanticColors.accentBlue,
                maxLines = 1,
                modifier =
                    Modifier
                        .clickable(role = Role.Button) { onUndo(undoTransaction) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}
