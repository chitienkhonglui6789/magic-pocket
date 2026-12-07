package com.magicpocket.app.platform.lock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.CtaShape
import com.magicpocket.app.ui.theme.LocalSemanticColors
import kotlinx.coroutines.launch

@Composable
fun AppLockGateScreen(
    canUseBiometric: Boolean,
    hasPinConfigured: Boolean,
    onRequestBiometric: () -> Unit,
    onVerifyPin: suspend (String) -> Boolean,
    onOpenQuickAddLockedMode: () -> Unit,
    modifier: Modifier = Modifier,
    pinFocusTrigger: Int = 0,
) {
    var pinInput by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pinFocusRequester = remember { FocusRequester() }

    LaunchedEffect(pinFocusTrigger, hasPinConfigured, canUseBiometric) {
        if (hasPinConfigured && (!canUseBiometric || pinFocusTrigger > 0)) {
            runCatching { pinFocusRequester.requestFocus() }
        }
    }

    fun submitPin() {
        if (verifying || pinInput.length < 4) return
        verifying = true
        showError = false
        scope.launch {
            val ok = onVerifyPin(pinInput)
            verifying = false
            if (!ok) {
                showError = true
                pinInput = ""
            }
        }
    }

    val semanticColors = LocalSemanticColors.current

    Surface(
        modifier = modifier.fillMaxSize(),
        color = semanticColors.entryBackground,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                tint = semanticColors.accentBlue,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.lock_gate_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.lock_gate_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            if (hasPinConfigured) {
                Spacer(modifier = Modifier.height(24.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { raw ->
                        if (raw.length <= 6 && raw.all { it.isDigit() }) {
                            pinInput = raw
                            showError = false
                        }
                    },
                    label = { Text(stringResource(R.string.lock_gate_pin_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions = KeyboardActions(onDone = { submitPin() }),
                    isError = showError,
                    supportingText =
                        if (showError) {
                            { Text(stringResource(R.string.lock_gate_wrong_pin)) }
                        } else {
                            null
                        },
                    singleLine = true,
                    shape = CtaShape,
                    colors =
                        OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = semanticColors.accentBlue,
                            unfocusedBorderColor = semanticColors.hairlineBorder,
                            focusedContainerColor = semanticColors.entryBackground,
                            unfocusedContainerColor = semanticColors.entryBackground,
                            focusedLabelColor = semanticColors.accentBlue,
                            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            cursorColor = semanticColors.accentBlue,
                            errorBorderColor = MaterialTheme.colorScheme.error,
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(pinFocusRequester),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { submitPin() },
                    enabled = pinInput.length in 4..6 && !verifying,
                    shape = CtaShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = semanticColors.ctaContainer,
                            contentColor = semanticColors.ctaContent,
                            disabledContainerColor = semanticColors.ctaDisabledContainer,
                            disabledContentColor = semanticColors.ctaDisabledContent,
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                ) {
                    Text(
                        text = stringResource(R.string.lock_gate_unlock_btn),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (canUseBiometric) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onRequestBiometric,
                    shape = CtaShape,
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            containerColor = semanticColors.entryBackground,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.lock_gate_biometric_btn),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            TextButton(
                onClick = onOpenQuickAddLockedMode,
                colors =
                    ButtonDefaults.textButtonColors(
                        contentColor = semanticColors.accentBlue,
                    ),
            ) {
                Text(stringResource(R.string.lock_gate_quick_add_btn))
            }
        }
    }
}
