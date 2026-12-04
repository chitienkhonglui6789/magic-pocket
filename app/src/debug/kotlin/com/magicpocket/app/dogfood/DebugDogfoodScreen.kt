package com.magicpocket.app.dogfood

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.di.AppContainer
import com.magicpocket.app.di.DogfoodStatsSnapshot
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugDogfoodScreen(
    container: AppContainer,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<DogfoodStatsSnapshot?>(null) }

    LaunchedEffect(container) {
        snapshot = container.dogfoodTelemetryHook.loadSnapshot()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dogfood_title)) },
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
            item(key = "dogfood_notice") {
                Text(
                    text = stringResource(R.string.dogfood_local_only_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            snapshot?.let { data ->
                item(key = "dogfood_habits_card") {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.dogfood_section_habits),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            MetricRow(
                                label = stringResource(R.string.dogfood_metric_recorded_days),
                                value =
                                    stringResource(
                                        R.string.dogfood_value_recorded_days,
                                        data.recordedDaysCount,
                                        data.totalDaysObserved,
                                        data.recordedDaysPercent,
                                    ),
                            )
                            HorizontalDivider()
                            MetricRow(
                                label = stringResource(R.string.dogfood_metric_txns_per_day),
                                value = data.averageTxnsPerDay,
                            )
                            HorizontalDivider()
                            MetricRow(
                                label = stringResource(R.string.dogfood_metric_uncategorized),
                                value =
                                    stringResource(
                                        R.string.dogfood_value_ratio_format,
                                        data.uncategorizedPercent,
                                        data.uncategorizedCount,
                                        data.totalCategorizableCount,
                                    ),
                            )
                        }
                    }
                }

                item(key = "dogfood_friction_card") {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.dogfood_section_friction),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            MetricRow(
                                label = stringResource(R.string.dogfood_metric_edited_1m),
                                value =
                                    stringResource(
                                        R.string.dogfood_value_ratio_format,
                                        data.editedWithinOneMinutePercent,
                                        data.editedWithinOneMinuteCount,
                                        data.totalSavedCount,
                                    ),
                            )
                            HorizontalDivider()
                            MetricRow(
                                label = stringResource(R.string.dogfood_metric_undo_count),
                                value = data.undoCount.toString(),
                            )
                            HorizontalDivider()
                            val medianMs = data.medianOpenToSaveMs
                            val averageMs = data.averageOpenToSaveMs
                            MetricRow(
                                label = stringResource(R.string.dogfood_metric_open_to_save),
                                value =
                                    if (medianMs != null && averageMs != null) {
                                        stringResource(
                                            R.string.dogfood_value_latency_format,
                                            formatSeconds(medianMs),
                                            formatSeconds(averageMs),
                                        )
                                    } else {
                                        stringResource(R.string.dogfood_no_samples)
                                    },
                            )
                        }
                    }
                }

                item(key = "dogfood_sources_card") {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.dogfood_section_sources),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            MetricRow(
                                label = stringResource(R.string.dogfood_source_app),
                                value = data.appSourceCount.toString(),
                            )
                            MetricRow(
                                label = stringResource(R.string.dogfood_source_widget),
                                value = data.widgetSourceCount.toString(),
                            )
                            MetricRow(
                                label = stringResource(R.string.dogfood_source_shortcut),
                                value = data.shortcutSourceCount.toString(),
                            )
                            MetricRow(
                                label = stringResource(R.string.dogfood_source_tile),
                                value = data.tileSourceCount.toString(),
                            )
                            MetricRow(
                                label = stringResource(R.string.dogfood_source_reminder),
                                value = data.reminderSourceCount.toString(),
                            )
                        }
                    }
                }

                item(key = "dogfood_reset") {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                container.dogfoodTelemetryHook.resetCounters()
                                snapshot = container.dogfoodTelemetryHook.loadSnapshot()
                            }
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.dogfood_reset_btn))
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun formatSeconds(millis: Long): String = String.format(Locale.US, "%.1fs", millis / 1000.0)
