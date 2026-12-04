package com.magicpocket.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.KeypadDigitTextStyle
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.parser.KeypadToken

@Composable
fun AmountKeypad(
    unit: AmountUnit,
    saveEnabled: Boolean,
    saveButtonLabel: String,
    isSaving: Boolean,
    onToken: (KeypadToken) -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = rememberAppHapticPerformer()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                OperatorKey(
                    label = stringResource(R.string.key_plus),
                    speechDescription = stringResource(R.string.cd_key_plus),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.PLUS)
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                OperatorKey(
                    label = stringResource(R.string.key_minus),
                    speechDescription = stringResource(R.string.cd_key_minus),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.MINUS)
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (unit == AmountUnit.K) {
                    DigitKey(
                        label = stringResource(R.string.key_tr),
                        speechDescription = stringResource(R.string.cd_key_tr),
                        isSecondary = true,
                        onClick = {
                            haptic.perform(AppHapticType.KEY_TAP)
                            onToken(KeypadToken.TR)
                        },
                    )
                } else {
                    DigitKey(
                        label = stringResource(R.string.key_000),
                        speechDescription = stringResource(R.string.cd_key_000),
                        isSecondary = true,
                        onClick = {
                            haptic.perform(AppHapticType.KEY_TAP)
                            onToken(KeypadToken.D000)
                        },
                    )
                }

                DigitKey(
                    label = stringResource(R.string.key_0),
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.D0)
                    },
                )

                DigitKey(
                    label = stringResource(R.string.key_dot),
                    speechDescription = stringResource(R.string.cd_key_dot),
                    enabled = unit == AmountUnit.K,
                    isSecondary = true,
                    onClick = {
                        haptic.perform(AppHapticType.KEY_TAP)
                        onToken(KeypadToken.DOT)
                    },
                )

                val isSaveReady = saveEnabled && !isSaving
                Surface(
                    onClick = {
                        if (isSaveReady) {
                            onSaveClick()
                        } else if (!isSaving) {
                            haptic.perform(AppHapticType.REJECT)
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(18.dp),
                    color =
                        if (isSaveReady) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    contentColor =
                        if (isSaveReady) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                    modifier =
                        Modifier
                            .weight(1.65f)
                            .heightIn(min = 56.dp)
                            .semantics {
                                role = Role.Button
                                if (!isSaveReady) {
                                    disabled()
                                }
                            },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = saveButtonLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.DigitKey(
    label: String,
    onClick: () -> Unit,
    speechDescription: String = label,
    enabled: Boolean = true,
    isSecondary: Boolean = false,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color =
            if (isSecondary) {
                MaterialTheme.colorScheme.surfaceContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        contentColor =
            when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                isSecondary -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            },
        modifier =
            Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 54.dp)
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
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RowScope.OperatorKey(
    label: String,
    speechDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier =
            Modifier
                .weight(1.65f)
                .defaultMinSize(minHeight = 54.dp)
                .semantics { contentDescription = speechDescription },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = KeypadDigitTextStyle,
                fontWeight = FontWeight.SemiBold,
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
    val cd = stringResource(R.string.cd_key_backspace)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .weight(1.65f)
                .defaultMinSize(minHeight = 54.dp)
                .clip(RoundedCornerShape(16.dp))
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
