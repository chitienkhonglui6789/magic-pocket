package com.magicpocket.app.feature.settings

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.theme.CardShape
import com.magicpocket.app.ui.theme.CtaShape
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.app.ui.theme.PillShape

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppLockSetupScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val context = LocalContext.current
    val semanticColors = LocalSemanticColors.current
    val biometricAvailable = remember(context) { canAuthenticateBiometric(context) }

    var showPinDialog by rememberSaveable { mutableStateOf(false) }
    var showDisableLockDialog by rememberSaveable { mutableStateOf(false) }
    var enableLockAfterPin by rememberSaveable { mutableStateOf(false) }
    var pinDialogWrongOldError by remember { mutableStateOf(false) }

    val hasPin = !prefs.pinHash.isNullOrEmpty() && !prefs.pinSalt.isNullOrEmpty()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SettingsEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.message.asString(context))
                }

                SettingsEffect.PinSaveFailedWrongOld -> {
                    pinDialogWrongOldError = true
                }

                SettingsEffect.PinSaved -> {
                    showPinDialog = false
                    pinDialogWrongOldError = false
                }

                SettingsEffect.LockDisabled -> {
                    showDisableLockDialog = false
                    pinDialogWrongOldError = false
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = semanticColors.listBackground,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_lock_setup_title)) },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = semanticColors.listBackground,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_left),
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "lock_toggle_card") {
                Card(
                    shape = CardShape,
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.lock_setup_toggle_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.lock_setup_toggle_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.lockEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        if (!hasPin) {
                                            enableLockAfterPin = true
                                            pinDialogWrongOldError = false
                                            showPinDialog = true
                                        } else {
                                            viewModel.onEvent(SettingsEvent.SetLockEnabled(true))
                                        }
                                    } else if (hasPin) {
                                        pinDialogWrongOldError = false
                                        showDisableLockDialog = true
                                    } else {
                                        viewModel.onEvent(SettingsEvent.SetLockEnabled(false))
                                    }
                                },
                            )
                        }

                        Text(
                            text =
                                if (biometricAvailable) {
                                    stringResource(R.string.lock_setup_biometric_available)
                                } else {
                                    stringResource(R.string.lock_setup_biometric_unavailable)
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (!hasPin) {
                            Text(
                                text = stringResource(R.string.lock_setup_pin_required_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = semanticColors.accentBlue,
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                enableLockAfterPin = false
                                pinDialogWrongOldError = false
                                showPinDialog = true
                            },
                            shape = CtaShape,
                            border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(
                                if (hasPin) {
                                    stringResource(R.string.lock_setup_change_pin)
                                } else {
                                    stringResource(R.string.lock_setup_set_pin)
                                },
                            )
                        }
                    }
                }
            }

            item(key = "lock_options_card") {
                Card(
                    shape = CardShape,
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .padding(16.dp)
                                .alpha(if (prefs.lockEnabled) 1f else 0.55f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.lock_setup_timeout_label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )

                        val timeoutOptions =
                            listOf(
                                0 to R.string.lock_timeout_immediate,
                                30 to R.string.lock_timeout_30s,
                                60 to R.string.lock_timeout_1m,
                                300 to R.string.lock_timeout_5m,
                            )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            timeoutOptions.forEach { (sec, labelRes) ->
                                val isSelected = prefs.lockTimeoutSec == sec
                                FilterChip(
                                    selected = isSelected,
                                    enabled = prefs.lockEnabled,
                                    onClick = { viewModel.onEvent(SettingsEvent.SetLockTimeout(sec)) },
                                    label = { Text(stringResource(labelRes)) },
                                    shape = PillShape,
                                    colors =
                                        FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            labelColor = MaterialTheme.colorScheme.onSurface,
                                            selectedContainerColor = semanticColors.accentBlueTint,
                                            selectedLabelColor = semanticColors.accentBlue,
                                        ),
                                    border =
                                        FilterChipDefaults.filterChipBorder(
                                            enabled = prefs.lockEnabled,
                                            selected = isSelected,
                                            borderColor = semanticColors.hairlineBorder,
                                            selectedBorderColor = semanticColors.accentBlueBorder,
                                            borderWidth = 1.dp,
                                            selectedBorderWidth = 1.dp,
                                        ),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.lock_setup_hide_notif_amounts),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                            )
                            Switch(
                                checked = prefs.hideAmountsInNotificationsWhenLocked,
                                enabled = prefs.lockEnabled,
                                onCheckedChange = {
                                    viewModel.onEvent(
                                        SettingsEvent.SetHideAmountsInNotifications(it),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        PinSetupDialog(
            hasExistingPin = hasPin,
            wrongOldPin = pinDialogWrongOldError,
            onClearWrongOld = { pinDialogWrongOldError = false },
            onSave = { oldPin, newPin ->
                viewModel.onEvent(
                    SettingsEvent.SavePin(
                        oldPin = oldPin,
                        newPin = newPin,
                        enableLock = enableLockAfterPin,
                    ),
                )
            },
            onDismiss = {
                showPinDialog = false
                pinDialogWrongOldError = false
            },
        )
    }

    if (showDisableLockDialog) {
        DisableLockConfirmDialog(
            wrongPin = pinDialogWrongOldError,
            onClearError = { pinDialogWrongOldError = false },
            onConfirm = { pin -> viewModel.onEvent(SettingsEvent.DisableLockWithPin(pin)) },
            onDismiss = {
                showDisableLockDialog = false
                pinDialogWrongOldError = false
            },
        )
    }
}

@Composable
private fun DisableLockConfirmDialog(
    wrongPin: Boolean,
    onClearError: () -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    val canSubmit = pin.length in 4..6

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        title = { Text(stringResource(R.string.lock_disable_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.lock_disable_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        if (raw.length <= 6 && raw.all { it.isDigit() }) {
                            pin = raw
                            onClearError()
                        }
                    },
                    label = { Text(stringResource(R.string.lock_pin_old_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions =
                        KeyboardActions(
                            onDone = { if (canSubmit) onConfirm(pin) },
                        ),
                    isError = wrongPin,
                    supportingText =
                        if (wrongPin) {
                            { Text(stringResource(R.string.lock_pin_wrong_old)) }
                        } else {
                            null
                        },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(pin) },
                enabled = canSubmit,
            ) {
                Text(stringResource(R.string.pocket_adjust_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pocket_cancel))
            }
        },
    )
}

@Composable
private fun PinSetupDialog(
    hasExistingPin: Boolean,
    wrongOldPin: Boolean,
    onClearWrongOld: () -> Unit,
    onSave: (oldPin: String?, newPin: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }

    val validLength = newPin.length in 4..6
    val pinsMatch = newPin == confirmPin && validLength
    val canSubmit = pinsMatch && (!hasExistingPin || oldPin.length in 4..6)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        title = {
            Text(
                if (hasExistingPin) {
                    stringResource(R.string.lock_pin_dialog_title_change)
                } else {
                    stringResource(R.string.lock_pin_dialog_title_set)
                },
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasExistingPin) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { raw ->
                            if (raw.length <= 6 && raw.all { it.isDigit() }) {
                                oldPin = raw
                                onClearWrongOld()
                            }
                        },
                        label = { Text(stringResource(R.string.lock_pin_old_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = wrongOldPin,
                        supportingText =
                            if (wrongOldPin) {
                                { Text(stringResource(R.string.lock_pin_wrong_old)) }
                            } else {
                                null
                            },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = newPin,
                    onValueChange = { raw ->
                        if (raw.length <= 6 && raw.all { it.isDigit() }) {
                            newPin = raw
                        }
                    },
                    label = { Text(stringResource(R.string.lock_pin_new_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = newPin.isNotEmpty() && !validLength,
                    supportingText =
                        if (newPin.isNotEmpty() && !validLength) {
                            { Text(stringResource(R.string.lock_pin_invalid_length)) }
                        } else {
                            null
                        },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { raw ->
                        if (raw.length <= 6 && raw.all { it.isDigit() }) {
                            confirmPin = raw
                        }
                    },
                    label = { Text(stringResource(R.string.lock_pin_confirm_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = confirmPin.isNotEmpty() && confirmPin != newPin,
                    supportingText =
                        if (confirmPin.isNotEmpty() && confirmPin != newPin) {
                            { Text(stringResource(R.string.lock_pin_mismatch)) }
                        } else {
                            null
                        },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(oldPin.takeIf { hasExistingPin }, newPin) },
                enabled = canSubmit,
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

private fun canAuthenticateBiometric(context: Context): Boolean {
    val manager = BiometricManager.from(context)
    val authenticators =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
    return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
}
