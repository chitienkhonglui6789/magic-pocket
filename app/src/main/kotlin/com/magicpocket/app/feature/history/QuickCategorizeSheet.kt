package com.magicpocket.app.feature.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.CategoryChip
import com.magicpocket.app.ui.components.EmptyState
import com.magicpocket.app.ui.components.MoneyText
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.TransactionType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickCategorizeSheet(
    state: QuickCategorizeState,
    onAssignCategory: (Long) -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onConfirmBulk: () -> Unit,
    onDismissBulk: () -> Unit,
    onDismiss: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.quick_categorize_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (state.totalPendingCount > 0) {
                    Text(
                        text =
                            stringResource(
                                R.string.quick_categorize_progress_format,
                                state.currentIndex,
                                state.totalPendingCount,
                            ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            AnimatedVisibility(visible = state.bulkPrompt != null) {
                val prompt = state.bulkPrompt
                if (prompt != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        R.string.quick_categorize_bulk_prompt_format,
                                        prompt.totalCount,
                                        prompt.notePreview,
                                    ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TextButton(
                                    onClick = onDismissBulk,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text(stringResource(R.string.quick_categorize_bulk_dismiss))
                                }
                                Button(
                                    onClick = onConfirmBulk,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Text(
                                        stringResource(
                                            R.string.quick_categorize_bulk_apply_format,
                                            prompt.totalCount,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val tx = state.currentTransaction
            if (tx == null) {
                EmptyState(
                    title = stringResource(R.string.quick_categorize_done_title),
                    subtitle = stringResource(R.string.quick_categorize_done_subtitle),
                    iconRes = R.drawable.ic_check,
                )
                Button(
                    onClick = onDismiss,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.action_close))
                }
            } else {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            val typeLabel =
                                if (tx.type == TransactionType.INCOME) {
                                    stringResource(R.string.txn_type_income)
                                } else {
                                    stringResource(R.string.txn_type_expense)
                                }
                            Text(
                                text = typeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color =
                                    if (tx.type == TransactionType.INCOME) {
                                        semanticColors.income
                                    } else {
                                        semanticColors.expense
                                    },
                            )
                            Text(
                                text =
                                    listOfNotNull(
                                        state.currentDateLabel?.asString(),
                                        state.currentPocketName.takeIf { it.isNotEmpty() },
                                    ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        MoneyText(
                            money = tx.amount,
                            style = MaterialTheme.typography.headlineMedium,
                            prefix = if (tx.type == TransactionType.INCOME) "+" else "−",
                            color =
                                if (tx.type == TransactionType.INCOME) {
                                    semanticColors.income
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                        )

                        if (!tx.note.isNullOrBlank()) {
                            Text(
                                text = tx.note.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                HorizontalDivider()

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.categoriesForCurrent.forEach { cat ->
                        CategoryChip(
                            category = cat,
                            isSelected = false,
                            isSuggested = false,
                            onClick = { onAssignCategory(cat.id) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.canUndo) {
                        OutlinedButton(
                            onClick = onUndo,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_undo),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.quick_categorize_undo))
                        }
                    }
                    OutlinedButton(
                        onClick = onSkip,
                        enabled = state.totalPendingCount > 1,
                        modifier =
                            Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.quick_categorize_skip))
                    }
                }
            }
        }
    }
}
