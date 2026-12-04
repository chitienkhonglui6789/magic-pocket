package com.magicpocket.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.domain.model.Money

@Composable
fun MonthlyBudgetDialog(
    currentBudget: Money?,
    onSave: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var budgetText by rememberSaveable(currentBudget?.amountVnd) {
        mutableStateOf(currentBudget?.amountVnd?.toString().orEmpty())
    }
    val parsed = budgetText.trim().toLongOrNull()
    val valid = parsed != null && parsed in 1L..Money.MAX_AMOUNT.amountVnd

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.stats_budget_dialog_title)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() } && raw.length <= 12) {
                            budgetText = raw
                        }
                    },
                    label = { Text(stringResource(R.string.stats_budget_dialog_label)) },
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions =
                        KeyboardActions(
                            onDone = { if (valid) onSave(parsed) },
                        ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (currentBudget != null) {
                    TextButton(
                        onClick = { onSave(null) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.stats_budget_dialog_clear))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let(onSave) },
                enabled = valid,
            ) {
                Text(stringResource(R.string.pocket_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pocket_cancel))
            }
        },
    )
}
