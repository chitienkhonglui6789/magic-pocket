package com.magicpocket.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.LocalMotionPreferences
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.MoneyFormatter
import kotlin.math.abs

@Immutable
sealed interface LastSavedDisplay {
    data object EmptyToday : LastSavedDisplay

    data class TransactionSaved(
        val transaction: Transaction,
        val pocketName: String,
        val saveNonce: Int,
        val dateLabel: UiText? = null,
    ) : LastSavedDisplay
}

@Composable
fun LastSavedLine(
    display: LastSavedDisplay,
    onEditLastTransaction: (Long) -> Unit,
    onUndoLastTransaction: (Transaction) -> Unit,
    modifier: Modifier = Modifier,
    allowEdit: Boolean = true,
) {
    val motion = LocalMotionPreferences.current
    val haptic = rememberAppHapticPerformer()
    val duration = motion.scaleDurationMillis(240)

    AnimatedContent(
        targetState = display,
        transitionSpec = {
            if (duration == 0) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                (slideInVertically(tween(duration)) { it / 2 } + fadeIn(tween(duration)))
                    .togetherWith(fadeOut(tween(duration / 2)))
            }
        },
        label = "LastSavedLineAnim",
        modifier = modifier.fillMaxWidth(),
    ) { state ->
        when (state) {
            LastSavedDisplay.EmptyToday -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.last_saved_empty_prompt),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            is LastSavedDisplay.TransactionSaved -> {
                val tx = state.transaction
                val absAmount = Money(abs(tx.amount.amountVnd))
                val compactValue = MoneyFormatter.formatCompact(absAmount)
                val compactAmount =
                    when (tx.type) {
                        TransactionType.EXPENSE -> {
                            "−$compactValue"
                        }

                        TransactionType.INCOME -> {
                            "+$compactValue"
                        }

                        TransactionType.ADJUSTMENT -> {
                            val sign = if (tx.amount.isPositive) "+" else "−"
                            "$sign$compactValue"
                        }
                    }

                val dateText = state.dateLabel?.asString()
                val shortNote = tx.note?.trim()?.takeIf { it.isNotEmpty() }

                val summary =
                    when (tx.type) {
                        TransactionType.ADJUSTMENT -> {
                            if (dateText != null) {
                                stringResource(
                                    R.string.last_saved_adjustment_dated_format,
                                    compactAmount,
                                    dateText,
                                    state.pocketName,
                                )
                            } else {
                                stringResource(
                                    R.string.last_saved_adjustment_format,
                                    compactAmount,
                                    state.pocketName,
                                )
                            }
                        }

                        TransactionType.EXPENSE, TransactionType.INCOME -> {
                            when {
                                dateText != null -> {
                                    stringResource(
                                        R.string.last_saved_txn_v2_dated_format,
                                        compactAmount,
                                        dateText,
                                        state.pocketName,
                                    )
                                }

                                shortNote != null -> {
                                    stringResource(
                                        R.string.last_saved_txn_v2_note_format,
                                        compactAmount,
                                        state.pocketName,
                                        shortNote,
                                    )
                                }

                                else -> {
                                    stringResource(
                                        R.string.last_saved_txn_v2_format,
                                        compactAmount,
                                        state.pocketName,
                                    )
                                }
                            }
                        }
                    }

                val words = MoneyFormatter.formatVietnameseWords(absAmount)
                val spokenAmount =
                    when (tx.type) {
                        TransactionType.EXPENSE -> stringResource(R.string.cd_money_minus_format, words)
                        TransactionType.INCOME -> stringResource(R.string.cd_money_plus_format, words)
                        TransactionType.ADJUSTMENT -> MoneyFormatter.formatVietnameseWords(tx.amount)
                    }
                val spokenSummary =
                    when (tx.type) {
                        TransactionType.ADJUSTMENT -> {
                            if (dateText != null) {
                                stringResource(
                                    R.string.last_saved_adjustment_dated_format,
                                    spokenAmount,
                                    dateText,
                                    state.pocketName,
                                )
                            } else {
                                stringResource(
                                    R.string.last_saved_adjustment_format,
                                    spokenAmount,
                                    state.pocketName,
                                )
                            }
                        }

                        TransactionType.EXPENSE, TransactionType.INCOME -> {
                            when {
                                dateText != null -> {
                                    stringResource(
                                        R.string.last_saved_txn_v2_dated_format,
                                        spokenAmount,
                                        dateText,
                                        state.pocketName,
                                    )
                                }

                                shortNote != null -> {
                                    stringResource(
                                        R.string.last_saved_txn_v2_note_format,
                                        spokenAmount,
                                        state.pocketName,
                                        shortNote,
                                    )
                                }

                                else -> {
                                    stringResource(
                                        R.string.last_saved_txn_v2_format,
                                        spokenAmount,
                                        state.pocketName,
                                    )
                                }
                            }
                        }
                    }

                val canEditRow = allowEdit && tx.type != TransactionType.ADJUSTMENT
                val undoLabel = stringResource(R.string.action_undo)
                val editLabel = stringResource(R.string.action_edit)
                val cdLine =
                    if (canEditRow) {
                        stringResource(R.string.cd_last_saved_row, spokenSummary)
                    } else {
                        stringResource(R.string.cd_last_saved_row_readonly, spokenSummary)
                    }
                val cdUndo = stringResource(R.string.cd_undo_last_saved)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .then(
                                if (canEditRow) {
                                    Modifier.clickable { onEditLastTransaction(tx.id) }
                                } else {
                                    Modifier
                                },
                            ).semantics {
                                contentDescription = cdLine
                                customActions =
                                    buildList {
                                        add(
                                            CustomAccessibilityAction(undoLabel) {
                                                onUndoLastTransaction(tx)
                                                true
                                            },
                                        )
                                        if (canEditRow) {
                                            add(
                                                CustomAccessibilityAction(editLabel) {
                                                    onEditLastTransaction(tx.id)
                                                    true
                                                },
                                            )
                                        }
                                    }
                            },
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                haptic.perform(AppHapticType.UNDO)
                                onUndoLastTransaction(tx)
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_undo),
                                contentDescription = cdUndo,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (canEditRow) {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier =
                                    Modifier
                                        .padding(end = 8.dp)
                                        .size(18.dp),
                            )
                        } else {
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                    }
                }
            }
        }
    }
}
