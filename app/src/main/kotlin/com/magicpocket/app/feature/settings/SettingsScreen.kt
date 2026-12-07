package com.magicpocket.app.feature.settings

import android.Manifest
import android.os.Build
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.asString
import com.magicpocket.app.ui.components.hasNotificationPermission
import com.magicpocket.app.ui.components.openNotificationSettings
import com.magicpocket.app.ui.theme.CardShape
import com.magicpocket.app.ui.theme.CtaShape
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.app.ui.theme.PillShape
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.ReminderStatus
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BACKUP_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAppLock: () -> Unit,
    onOpenBatteryGuide: () -> Unit,
    onOpenAboutLogs: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDogfoodStats: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semanticColors = LocalSemanticColors.current

    var showReminderTimePicker by rememberSaveable { mutableStateOf(false) }
    var pendingPermissionEnable by rememberSaveable { mutableStateOf(false) }
    var showNotifRationale by rememberSaveable { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var notifPermissionGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    notifPermissionGranted = hasNotificationPermission(context)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val deniedMessage = stringResource(R.string.settings_notif_permission_denied)
    val openSettingsLabel = stringResource(R.string.settings_open_system_settings)

    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            notifPermissionGranted = granted
            val shouldEnable = pendingPermissionEnable
            pendingPermissionEnable = false
            if (granted && shouldEnable) {
                viewModel.onEvent(SettingsEvent.SetReminderEnabled(true))
            } else if (!granted) {
                scope.launch {
                    val result =
                        snackbarHostState.showSnackbar(
                            message = deniedMessage,
                            actionLabel = openSettingsLabel,
                            duration = SnackbarDuration.Long,
                        )
                    if (result == SnackbarResult.ActionPerformed) {
                        openNotificationSettings(context)
                    }
                }
            }
        }

    fun requestDailyReminderToggle(enable: Boolean) {
        if (!enable) {
            viewModel.onEvent(SettingsEvent.SetReminderEnabled(false))
            return
        }

        if (hasNotificationPermission(context)) {
            notifPermissionGranted = true
            viewModel.onEvent(SettingsEvent.SetReminderEnabled(true))
        } else {
            pendingPermissionEnable = true
            showNotifRationale = true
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
                title = { Text(stringResource(R.string.settings_title)) },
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
            item(key = "section_entry_header") {
                SectionHeader(stringResource(R.string.settings_section_entry))
            }

            item(key = "section_entry_card") {
                Card(
                    shape = CardShape,
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                ) {
                    Column {
                        SettingsUnitSelectorRow(
                            selectedUnit = prefs.unit,
                            onSelectUnit = { unit ->
                                viewModel.onEvent(SettingsEvent.SetUnit(unit))
                            },
                        )
                        HorizontalDivider(
                            color = semanticColors.hairlineBorder,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_haptics_title),
                            subtitle = stringResource(R.string.settings_haptics_subtitle),
                            checked = prefs.hapticsEnabled,
                            onCheckedChange = {
                                viewModel.onEvent(SettingsEvent.SetHapticsEnabled(it))
                            },
                        )
                        HorizontalDivider(
                            color = semanticColors.hairlineBorder,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_sound_title),
                            subtitle = stringResource(R.string.settings_sound_subtitle),
                            checked = prefs.soundOnSave,
                            onCheckedChange = {
                                viewModel.onEvent(SettingsEvent.SetSoundOnSave(it))
                            },
                        )
                    }
                }
            }

            item(key = "section_reminders_header") {
                SectionHeader(stringResource(R.string.settings_section_reminders))
            }

            item(key = "section_reminders_card") {
                Card(
                    shape = CardShape,
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                ) {
                    Column {
                        if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !notifPermissionGranted &&
                            prefs.reminderEnabled
                        ) {
                            Surface(
                                color = semanticColors.accentBlueTint,
                            ) {
                                FlowRow(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_notif_permission_banner),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    TextButton(
                                        onClick = { openNotificationSettings(context) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) {
                                        Text(
                                            text = openSettingsLabel,
                                            color = semanticColors.accentBlue,
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(
                                color = semanticColors.hairlineBorder,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }

                        val reminderTimeText = formatMinuteOfDay(prefs.reminderMinuteOfDay)
                        val reminderSubtitle =
                            when {
                                !prefs.reminderEnabled -> {
                                    stringResource(R.string.settings_daily_reminder_off)
                                }

                                prefs.reminderState.status == ReminderStatus.STOPPED -> {
                                    stringResource(R.string.settings_daily_reminder_stopped)
                                }

                                prefs.reminderState.status == ReminderStatus.PAUSED -> {
                                    stringResource(
                                        R.string.settings_daily_reminder_paused_format,
                                        reminderTimeText,
                                    )
                                }

                                else -> {
                                    stringResource(
                                        R.string.settings_daily_reminder_time_format,
                                        reminderTimeText,
                                    )
                                }
                            }
                        val canPickReminderTime =
                            prefs.reminderEnabled &&
                                prefs.reminderState.status != ReminderStatus.STOPPED
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_daily_reminder_title),
                            subtitle = reminderSubtitle,
                            checked =
                                prefs.reminderEnabled &&
                                    prefs.reminderState.status != ReminderStatus.STOPPED,
                            onCheckedChange = { enabled ->
                                requestDailyReminderToggle(enabled)
                            },
                            onRowClick =
                                if (canPickReminderTime) {
                                    { showReminderTimePicker = true }
                                } else {
                                    null
                                },
                        )

                        state.adaptiveReminderMinuteOfDay?.let { suggestedMinute ->
                            val suggestedStr = formatMinuteOfDay(suggestedMinute)
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text =
                                        stringResource(
                                            R.string.settings_adaptive_reminder_format,
                                            suggestedStr,
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semanticColors.accentBlue,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            viewModel.onEvent(SettingsEvent.ApplyAdaptiveReminderTime)
                                        },
                                        shape = CtaShape,
                                        colors =
                                            ButtonDefaults.filledTonalButtonColors(
                                                containerColor = semanticColors.accentBlueTint,
                                                contentColor = semanticColors.accentBlue,
                                            ),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.settings_adaptive_reminder_apply,
                                                suggestedStr,
                                            ),
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            viewModel.onEvent(
                                                SettingsEvent.DismissAdaptiveReminderSuggestion,
                                            )
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) {
                                        Text(stringResource(R.string.settings_adaptive_reminder_dismiss))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            color = semanticColors.hairlineBorder,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )

                        SettingsActionRow(
                            title = stringResource(R.string.settings_battery_guide_title),
                            subtitle = stringResource(R.string.settings_battery_guide_subtitle),
                            onClick = onOpenBatteryGuide,
                        )
                    }
                }
            }

            item(key = "section_data_header") {
                SectionHeader(stringResource(R.string.settings_section_data))
            }

            item(key = "section_data_card") {
                Card(
                    shape = CardShape,
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, semanticColors.hairlineBorder),
                ) {
                    Column {
                        SettingsActionRow(
                            title = stringResource(R.string.settings_app_lock_title),
                            subtitle =
                                if (prefs.lockEnabled) {
                                    stringResource(R.string.settings_app_lock_on)
                                } else {
                                    stringResource(R.string.settings_app_lock_off)
                                },
                            onClick = onOpenAppLock,
                        )
                        HorizontalDivider(
                            color = semanticColors.hairlineBorder,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        val backupSubtitle =
                            prefs.lastBackupAtMillis?.let { ts ->
                                val formatted =
                                    BACKUP_TIME_FORMATTER.format(
                                        Instant.ofEpochMilli(ts).atZone(viewModel.clock.zoneId()),
                                    )
                                stringResource(R.string.settings_backup_last_format, formatted)
                            } ?: stringResource(R.string.settings_backup_never)
                        SettingsActionRow(
                            title = stringResource(R.string.settings_backup_title),
                            subtitle = backupSubtitle,
                            onClick = onOpenBackup,
                        )
                        HorizontalDivider(
                            color = semanticColors.hairlineBorder,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        SettingsActionRow(
                            title = stringResource(R.string.settings_about_title),
                            subtitle =
                                stringResource(
                                    R.string.settings_about_version_format,
                                    state.appVersion,
                                ),
                            onClick = onOpenAboutLogs,
                        )
                        if (state.isDogfoodAvailable) {
                            HorizontalDivider(
                                color = semanticColors.hairlineBorder,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            SettingsActionRow(
                                title = stringResource(R.string.settings_dogfood_title),
                                subtitle = stringResource(R.string.settings_dogfood_subtitle),
                                onClick = onOpenDogfoodStats,
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showReminderTimePicker) {
        SettingsTimePickerDialog(
            title = stringResource(R.string.settings_reminder_time_title),
            initialMinuteOfDay = prefs.reminderMinuteOfDay,
            onConfirm = { newMinute ->
                viewModel.onEvent(SettingsEvent.SetReminderTime(newMinute))
                showReminderTimePicker = false
            },
            onDismiss = { showReminderTimePicker = false },
        )
    }

    if (showNotifRationale) {
        AlertDialog(
            onDismissRequest = {
                showNotifRationale = false
                pendingPermissionEnable = false
            },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = CardShape,
            title = { Text(stringResource(R.string.settings_notif_permission_rationale_title)) },
            text = { Text(stringResource(R.string.settings_notif_permission_rationale_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotifRationale = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                ) {
                    Text(stringResource(R.string.settings_notif_permission_continue))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNotifRationale = false
                        pendingPermissionEnable = false
                    },
                ) {
                    Text(stringResource(R.string.pocket_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsUnitSelectorRow(
    selectedUnit: AmountUnit,
    onSelectUnit: (AmountUnit) -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_unit_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val options =
                listOf(
                    AmountUnit.K to R.string.settings_unit_k,
                    AmountUnit.D to R.string.settings_unit_d,
                )
            options.forEach { (unit, labelRes) ->
                val isSelected = selectedUnit == unit
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectUnit(unit) },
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
    }
}

@Composable
private fun SectionHeader(title: String) {
    val semanticColors = LocalSemanticColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = semanticColors.accentBlue,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .clickable {
                    if (onRowClick != null) {
                        onRowClick()
                    } else {
                        onCheckedChange(!checked)
                    }
                }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTimePickerDialog(
    title: String,
    initialMinuteOfDay: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val safeMin = initialMinuteOfDay.coerceIn(0, 23 * 60 + 59)
    val pickerState =
        rememberTimePickerState(
            initialHour = safeMin / 60,
            initialMinute = safeMin % 60,
            is24Hour = true,
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        title = { Text(title) },
        text = {
            TimePicker(state = pickerState)
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) },
            ) {
                Text(stringResource(R.string.settings_time_picker_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_time_picker_cancel))
            }
        },
    )
}

private fun formatMinuteOfDay(minuteOfDay: Int): String {
    val safe = minuteOfDay.coerceIn(0, 23 * 60 + 59)
    return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
}
