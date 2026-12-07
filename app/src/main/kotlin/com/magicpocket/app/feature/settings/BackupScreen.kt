package com.magicpocket.app.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.magicpocket.data.backup.BackupCrypto
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val FILE_TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
private val DISPLAY_TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BackupScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semanticColors = LocalSemanticColors.current
    val ioErrorMessage = stringResource(R.string.backup_err_io)
    val zoneId = viewModel.clock.zoneId()

    var showPlaintextWarning by rememberSaveable { mutableStateOf(false) }
    var encryptBackup by rememberSaveable { mutableStateOf(false) }
    var showEncryptPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var selectedCsvPeriodName by rememberSaveable { mutableStateOf(CsvExportPeriod.ALL.name) }
    val selectedCsvPeriod = CsvExportPeriod.valueOf(selectedCsvPeriodName)

    val exportJsonLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            val exportPassword = pendingExportPassword
            pendingExportPassword = null
            uri ?: return@rememberLauncherForActivityResult
            val stream = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
            if (stream != null) {
                viewModel.exportBackupToStream(stream, password = exportPassword)
            } else {
                scope.launch { snackbarHostState.showSnackbar(ioErrorMessage) }
            }
        }

    val openJsonLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            uri ?: return@rememberLauncherForActivityResult
            val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            if (stream != null) {
                viewModel.prepareRestoreFromStream(stream)
            } else {
                scope.launch { snackbarHostState.showSnackbar(ioErrorMessage) }
            }
        }

    val exportCsvLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            uri ?: return@rememberLauncherForActivityResult
            val stream = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
            if (stream != null) {
                viewModel.exportCsvToStream(selectedCsvPeriod, stream)
            } else {
                scope.launch { snackbarHostState.showSnackbar(ioErrorMessage) }
            }
        }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is SettingsEffect.ShowMessage) {
                snackbarHostState.showSnackbar(effect.message.asString(context))
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = semanticColors.listBackground,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title)) },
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
            if (state.isBackupBusy) {
                item(key = "busy_indicator") {
                    LinearProgressIndicator(
                        color = semanticColors.accentBlue,
                        trackColor = semanticColors.surfaceSecondary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "last_backup_status") {
                val statusText =
                    state.preferences.lastBackupAtMillis?.let { ts ->
                        stringResource(
                            R.string.backup_last_status_format,
                            formatDisplayTime(ts, zoneId),
                        )
                    } ?: stringResource(R.string.backup_never_status)
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item(key = "json_export_card") {
                Card(
                    shape = CardShape,
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.backup_export_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.backup_export_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable { encryptBackup = !encryptBackup }
                                    .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.backup_encrypt_toggle_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = stringResource(R.string.backup_encrypt_toggle_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = encryptBackup,
                                onCheckedChange = { encryptBackup = it },
                            )
                        }
                        Button(
                            onClick = {
                                if (encryptBackup) {
                                    showEncryptPasswordDialog = true
                                } else {
                                    pendingExportPassword = null
                                    showPlaintextWarning = true
                                }
                            },
                            enabled = !state.isBackupBusy,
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
                                    .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.backup_export_btn))
                        }
                    }
                }
            }

            item(key = "json_restore_card") {
                Card(
                    shape = CardShape,
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.backup_restore_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.backup_restore_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = {
                                openJsonLauncher.launch(arrayOf("application/json", "*/*"))
                            },
                            enabled = !state.isBackupBusy,
                            shape = CtaShape,
                            border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.backup_restore_btn))
                        }
                    }
                }
            }

            item(key = "csv_export_card") {
                Card(
                    shape = CardShape,
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.backup_csv_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.backup_csv_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val periodOptions =
                                listOf(
                                    CsvExportPeriod.ALL to R.string.backup_csv_period_all,
                                    CsvExportPeriod.THIS_MONTH to R.string.backup_csv_period_this_month,
                                    CsvExportPeriod.LAST_MONTH to R.string.backup_csv_period_last_month,
                                    CsvExportPeriod.LAST_90_DAYS to R.string.backup_csv_period_90_days,
                                )
                            periodOptions.forEach { (period, labelRes) ->
                                val isSelected = selectedCsvPeriod == period
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedCsvPeriodName = period.name },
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
                                            enabled = true,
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

                        OutlinedButton(
                            onClick = {
                                val stamp =
                                    FILE_TIMESTAMP_FORMATTER.format(
                                        Instant.ofEpochMilli(viewModel.clock.nowMillis()).atZone(zoneId),
                                    )
                                exportCsvLauncher.launch("magicpocket-transactions-$stamp.csv")
                            },
                            enabled = !state.isBackupBusy,
                            shape = CtaShape,
                            border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.backup_csv_btn))
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showPlaintextWarning) {
        AlertDialog(
            onDismissRequest = { showPlaintextWarning = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = CardShape,
            title = { Text(stringResource(R.string.backup_plaintext_warning_title)) },
            text = { Text(stringResource(R.string.backup_plaintext_warning_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPlaintextWarning = false
                        val stamp =
                            FILE_TIMESTAMP_FORMATTER.format(
                                Instant.ofEpochMilli(viewModel.clock.nowMillis()).atZone(zoneId),
                            )
                        exportJsonLauncher.launch("magicpocket-backup-$stamp.json")
                    },
                ) {
                    Text(stringResource(R.string.backup_plaintext_warning_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPlaintextWarning = false }) {
                    Text(stringResource(R.string.pocket_cancel))
                }
            },
        )
    }

    if (showEncryptPasswordDialog) {
        ExportEncryptionPasswordDialog(
            onConfirm = { password ->
                showEncryptPasswordDialog = false
                pendingExportPassword = password
                val stamp =
                    FILE_TIMESTAMP_FORMATTER.format(
                        Instant.ofEpochMilli(viewModel.clock.nowMillis()).atZone(zoneId),
                    )
                exportJsonLauncher.launch("magicpocket-backup-enc-$stamp.json")
            },
            onDismiss = { showEncryptPasswordDialog = false },
        )
    }

    state.pendingEncryptedRestore?.let {
        RestoreEncryptionPasswordDialog(
            errorText = state.encryptedRestoreError?.asString(context),
            isBusy = state.isBackupBusy,
            onConfirm = { password ->
                viewModel.onEvent(SettingsEvent.SubmitEncryptedRestorePassword(password))
            },
            onDismiss = { viewModel.onEvent(SettingsEvent.DismissPendingEncryptedRestore) },
        )
    }

    state.pendingRestore?.let { prepared ->
        val summary = prepared.summary
        val backupTimeText = formatDisplayTime(summary.createdAtMillis, zoneId)
        AlertDialog(
            onDismissRequest = {
                if (!state.isBackupBusy) {
                    viewModel.onEvent(SettingsEvent.DismissPendingRestore)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = CardShape,
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_restore_confirm_body_format,
                        summary.transactionCount,
                        summary.pocketCount,
                        backupTimeText,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.onEvent(SettingsEvent.ConfirmPendingRestore) },
                    enabled = !state.isBackupBusy,
                ) {
                    Text(stringResource(R.string.backup_restore_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.onEvent(SettingsEvent.DismissPendingRestore) },
                    enabled = !state.isBackupBusy,
                ) {
                    Text(stringResource(R.string.pocket_cancel))
                }
            },
        )
    }
}

@Composable
private fun ExportEncryptionPasswordDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val tooShort = password.isNotEmpty() && password.length < BackupCrypto.MIN_PASSWORD_LENGTH
    val mismatch = confirmPassword.isNotEmpty() && confirmPassword != password
    val canSubmit =
        password.length >= BackupCrypto.MIN_PASSWORD_LENGTH &&
            password == confirmPassword

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        title = { Text(stringResource(R.string.backup_encrypt_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.backup_encrypt_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    isError = tooShort,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tooShort) {
                    Text(
                        text = stringResource(R.string.backup_password_too_short),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text(stringResource(R.string.backup_password_confirm_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    isError = mismatch,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (mismatch) {
                    Text(
                        text = stringResource(R.string.backup_password_mismatch),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = canSubmit,
            ) {
                Text(stringResource(R.string.backup_encrypt_confirm_btn))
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
private fun RestoreEncryptionPasswordDialog(
    errorText: String?,
    isBusy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        title = { Text(stringResource(R.string.backup_restore_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.backup_restore_password_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    isError = errorText != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty() && !isBusy,
            ) {
                Text(stringResource(R.string.backup_restore_password_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pocket_cancel))
            }
        },
    )
}

private fun formatDisplayTime(
    epochMillis: Long,
    zoneId: ZoneId,
): String = DISPLAY_TIMESTAMP_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
