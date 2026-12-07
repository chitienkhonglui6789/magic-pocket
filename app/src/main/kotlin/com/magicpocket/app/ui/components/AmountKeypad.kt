package com.magicpocket.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.CtaShape
import com.magicpocket.app.ui.theme.KeypadDigitTextStyle
import com.magicpocket.app.ui.theme.KeypadKeyShape
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.KeypadToken

@Composable
fun AmountKeypad(
    selectedType: TransactionType?,
    unit: AmountUnit,
    saveEnabled: Boolean,
    isSaving: Boolean,
    onToken: (KeypadToken) -> Unit,
    onSelectType: (TransactionType) -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticColors.current
    val haptic = rememberAppHapticPerformer()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = semanticColors.entryBackground,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Row 1: 7 8 9 ⌫
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DigitKey(
                    label = stringResource(R.string.key_7),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D7)
                    },
                )
                DigitKey(
                    label = stringResource(R.string.key_8),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D8)
                    },
                )
                DigitKey(
                    label = stringResource(R.string.key_9),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D9)
                    },
                )
                BackspaceKey(
                    onTap = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.BACKSPACE)
                    },
                    onLongPress = {
                        haptic.perform(AppHapticType.UNDO)
                        onToken(KeypadToken.CLEAR)
                    },
                )
            }

            // Row 2: 4 5 6 +
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DigitKey(
                    label = stringResource(R.string.key_4),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D4)
                    },
                )
                DigitKey(
                    label = stringResource(R.string.key_5),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D5)
                    },
                )
                DigitKey(
                    label = stringResource(R.string.key_6),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D6)
                    },
                )
                SignSelectorKey(
                    label = stringResource(R.string.key_plus),
                    speechDescription = stringResource(R.string.cd_key_plus),
                    isSelected = selectedType == TransactionType.INCOME,
                    accentColor = semanticColors.income,
                    selectedTint = semanticColors.incomeTint,
                    selectedBorder = semanticColors.incomeBorder,
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onSelectType(TransactionType.INCOME)
                    },
                )
            }

            // Row 3: 1 2 3 −
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DigitKey(
                    label = stringResource(R.string.key_1),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D1)
                    },
                )
                DigitKey(
                    label = stringResource(R.string.key_2),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D2)
                    },
                )
                DigitKey(
                    label = stringResource(R.string.key_3),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D3)
                    },
                )
                SignSelectorKey(
                    label = stringResource(R.string.key_minus),
                    speechDescription = stringResource(R.string.cd_key_minus),
                    isSelected = selectedType == TransactionType.EXPENSE,
                    accentColor = semanticColors.expense,
                    selectedTint = semanticColors.expenseTint,
                    selectedBorder = semanticColors.expenseBorder,
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onSelectType(TransactionType.EXPENSE)
                    },
                )
            }

            // Row 4: (tr / 000) 0 . C
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (unit) {
                    AmountUnit.K -> {
                        SecondaryKey(
                            label = stringResource(R.string.key_tr),
                            speechDescription = stringResource(R.string.cd_key_tr),
                            enabled = true,
                            contentColor = semanticColors.accentBlue,
                            onClick = {
                                haptic.perform(AppHapticType.KEY_TAP)
                                onToken(KeypadToken.TR)
                            },
                        )
                    }

                    AmountUnit.D -> {
                        SecondaryKey(
                            label = stringResource(R.string.key_000),
                            speechDescription = stringResource(R.string.cd_key_000),
                            enabled = true,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                haptic.perform(AppHapticType.KEY_TAP)
                                onToken(KeypadToken.D000)
                            },
                        )
                    }
                }
                DigitKey(
                    label = stringResource(R.string.key_0),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D0)
                    },
                )
                SecondaryKey(
                    label = stringResource(R.string.key_dot),
                    speechDescription = stringResource(R.string.cd_key_dot),
                    enabled = unit == AmountUnit.K,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.DOT)
                    },
                )
                SecondaryKey(
                    label = stringResource(R.string.key_clear),
                    speechDescription = stringResource(R.string.cd_key_clear),
                    enabled = true,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = {
                        haptic.perform(AppHapticType.UNDO)
                        onToken(KeypadToken.CLEAR)
                    },
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Row 5: Full-width Save CTA
            SaveKey(
                selectedType = selectedType,
                saveEnabled = saveEnabled,
                isSaving = isSaving,
                onSaveClick = onSaveClick,
                onReject = { haptic.perform(AppHapticType.REJECT) },
            )
        }
    }
}

@Composable
private fun RowScope.DigitKey(
    label: String,
    onClick: () -> Unit,
    speechDescription: String = label,
) {
    val semanticColors = LocalSemanticColors.current
    Surface(
        onClick = onClick,
        shape = KeypadKeyShape,
        color = semanticColors.entryBackground,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, semanticColors.hairlineBorder),
        modifier =
            Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 52.dp)
                .semantics { contentDescription = speechDescription },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Text(
                text = label,
                style = KeypadDigitTextStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RowScope.SecondaryKey(
    label: String,
    speechDescription: String,
    enabled: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = KeypadKeyShape,
        color = semanticColors.surfaceSecondary,
        contentColor =
            if (enabled) {
                contentColor
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            },
        modifier =
            Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 52.dp)
                .semantics {
                    contentDescription = speechDescription
                    if (!enabled) {
                        disabled()
                    }
                },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Text(
                text = label,
                style = KeypadDigitTextStyle,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RowScope.SignSelectorKey(
    label: String,
    speechDescription: String,
    isSelected: Boolean,
    accentColor: Color,
    selectedTint: Color,
    selectedBorder: Color,
    onClick: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    Surface(
        onClick = onClick,
        shape = KeypadKeyShape,
        color = if (isSelected) selectedTint else semanticColors.surfaceSecondary,
        contentColor = accentColor,
        border = if (isSelected) BorderStroke(1.5.dp, selectedBorder) else null,
        modifier =
            Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 52.dp)
                .semantics {
                    contentDescription = speechDescription
                    selected = isSelected
                },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = KeypadDigitTextStyle,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SaveKey(
    selectedType: TransactionType?,
    saveEnabled: Boolean,
    isSaving: Boolean,
    onSaveClick: () -> Unit,
    onReject: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    val isSaveReady = saveEnabled && !isSaving

    val containerColor =
        when {
            !isSaveReady -> semanticColors.ctaDisabledContainer
            selectedType == TransactionType.INCOME -> semanticColors.income
            selectedType == TransactionType.EXPENSE -> semanticColors.expense
            else -> semanticColors.ctaDisabledContainer
        }

    val contentColor =
        when {
            !isSaveReady -> semanticColors.ctaDisabledContent
            selectedType == TransactionType.INCOME -> MaterialTheme.colorScheme.onTertiary
            selectedType == TransactionType.EXPENSE -> MaterialTheme.colorScheme.onError
            else -> semanticColors.ctaDisabledContent
        }

    Surface(
        onClick = {
            if (isSaveReady) {
                onSaveClick()
            } else if (!isSaving) {
                onReject()
            }
        },
        enabled = !isSaving,
        shape = CtaShape,
        color = containerColor,
        contentColor = contentColor,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .semantics {
                    role = Role.Button
                    if (!isSaveReady) {
                        disabled()
                    }
                },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            Text(
                text = stringResource(R.string.btn_save),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.BackspaceKey(
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    val cd = stringResource(R.string.cd_key_backspace)
    Surface(
        shape = KeypadKeyShape,
        color = semanticColors.surfaceSecondary,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 52.dp)
                .clip(KeypadKeyShape)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onTap,
                    onLongClick = onLongPress,
                ).semantics { contentDescription = cd },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_backspace),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
