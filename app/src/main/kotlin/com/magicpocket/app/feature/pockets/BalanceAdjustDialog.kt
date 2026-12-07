package com.magicpocket.app.feature.pockets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.CardShape
import com.magicpocket.app.ui.theme.KeypadKeyShape
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.parser.MoneyFormatter

@Composable
fun BalanceAdjustDialog(
    item: PocketWithBalance,
    onConfirm: (actualBalanceVnd: Long, note: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    var actualBalanceInput by rememberSaveable(item.pocket.id) {
        mutableStateOf(item.balance.amountVnd.toString())
    }
    var noteInput by rememberSaveable(item.pocket.id) { mutableStateOf("") }

    val parsedActual = actualBalanceInput.trim().toLongOrNull()
    val validActual =
        parsedActual?.takeIf { it in -Money.MAX_AMOUNT.amountVnd..Money.MAX_AMOUNT.amountVnd }
    val delta = validActual?.let { Money(it) - item.balance }
    val canConfirm = validActual != null && delta != null && !delta.isZero

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        title = { Text(stringResource(R.string.pocket_adjust_title)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.pocket_adjust_prompt_format, item.pocket.name),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text =
                        stringResource(
                            R.string.pocket_adjust_current_format,
                            MoneyFormatter.formatFull(item.balance),
                        ),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val isNegativeInput = actualBalanceInput.trimStart().startsWith("-")
                val toggleSignCd =
                    if (isNegativeInput) {
                        stringResource(R.string.cd_toggle_sign_negative)
                    } else {
                        stringResource(R.string.cd_toggle_sign_positive)
                    }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = actualBalanceInput,
                        onValueChange = { raw ->
                            if (raw.isEmpty() || raw == "-" || raw.toLongOrNull() != null) {
                                actualBalanceInput = raw
                            }
                        },
                        label = { Text(stringResource(R.string.pocket_adjust_actual_label)) },
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next,
                            ),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = { actualBalanceInput = toggleNumericSign(actualBalanceInput) },
                        shape = KeypadKeyShape,
                        colors =
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = semanticColors.surfaceSecondary,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier =
                            Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .semantics { contentDescription = toggleSignCd },
                    ) {
                        Text(
                            text = "±",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }

                if (delta != null) {
                    if (delta.isZero) {
                        Text(
                            text = stringResource(R.string.pocket_adjust_zero_delta),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val prefix = if (delta.isPositive) "+" else ""
                        Text(
                            text =
                                stringResource(
                                    R.string.pocket_adjust_delta_format,
                                    prefix + MoneyFormatter.formatFull(delta),
                                ),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color =
                                if (delta.isPositive) {
                                    semanticColors.income
                                } else {
                                    semanticColors.warningNeutral
                                },
                        )
                    }
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it.take(200) },
                    label = { Text(stringResource(R.string.pocket_adjust_note_label)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions =
                        KeyboardActions(
                            onDone = {
                                if (canConfirm) {
                                    validActual?.let { onConfirm(it, noteInput.trim().ifEmpty { null }) }
                                }
                            },
                        ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val actual = validActual ?: return@TextButton
                    onConfirm(actual, noteInput.trim().ifEmpty { null })
                },
                enabled = canConfirm,
            ) {
                Text(stringResource(R.string.btn_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pocket_cancel))
            }
        },
    )
}

internal fun toggleNumericSign(current: String): String {
    val trimmed = current.trim()
    return when {
        trimmed.startsWith("-") -> trimmed.removePrefix("-")
        trimmed.isEmpty() || trimmed == "0" -> "-"
        else -> "-$trimmed"
    }
}
