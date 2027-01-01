package io.openjarvis.android.ui.telemetry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.openjarvis.android.data.model.ProviderSavings
import io.openjarvis.android.data.model.TraceItem
import io.openjarvis.android.ui.components.ErrorBanner
import io.openjarvis.android.ui.components.MetricCard
import io.openjarvis.android.ui.components.SectionHeader
import io.openjarvis.android.ui.components.StatusBadge
import io.openjarvis.android.ui.components.formatDurationMs
import io.openjarvis.android.ui.components.formatNumberCompact
import io.openjarvis.android.ui.components.formatUsd
import io.openjarvis.android.ui.theme.JarvisColors

@Composable
fun TelemetryScreen(
    viewModel: TelemetryViewModel,
    onTraceClick: (TraceItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(JarvisColors.Background),
    ) {
        Surface(color = JarvisColors.Surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Telemetry & Traces",
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp),
                    )
                    Text(
                        text = "On-device performance, energy & cloud savings",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = viewModel::showResetDialog, enabled = !state.isLoading) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Reset telemetry",
                            tint = JarvisColors.TextMuted,
                        )
                    }
                    IconButton(onClick = viewModel::refresh, enabled = !state.isLoading) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = JarvisColors.Accent,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh telemetry",
                                tint = JarvisColors.Accent,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = JarvisColors.Border)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.errorMessage?.let { err ->
                item {
                    ErrorBanner(message = err, onRetry = viewModel::refresh)
                }
            }
            state.feedbackMessage?.let { msg ->
                item {
                    Surface(
                        color = JarvisColors.GreenDim.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, JarvisColors.Green.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = msg,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                        )
                    }
                }
            }

            // Session Overview Grid
            item { SectionHeader("Session Overview") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Total Requests",
                            value = state.stats.totalRequests.toString(),
                            subtitle = "local calls",
                            valueColor = JarvisColors.Accent,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Total Tokens",
                            value = formatNumberCompact(state.stats.totalTokens),
                            subtitle = "kept on-device",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Throughput",
                            value = String.format("%.1f", state.stats.avgThroughputTokPerSec),
                            subtitle = "tok / sec avg",
                            valueColor = JarvisColors.Purple,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Avg Power",
                            value = String.format("%.1fW", state.energy.avgPowerW),
                            subtitle = String.format("%.1f J total", state.energy.totalEnergyJ),
                            valueColor = JarvisColors.Amber,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Energy details strip
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = JarvisColors.Surface,
                    border = BorderStroke(1.dp, JarvisColors.Border),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = JarvisColors.Amber,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Energy Efficiency",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = String.format(
                                    "%.4f J/token · ITL p95 %.1fms · %.2f tok/W",
                                    state.energy.energyPerTokenJ,
                                    state.stats.avgP95ItlMs,
                                    state.stats.avgThroughputPerWatt,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }

            // Cloud Savings
            if (state.savings.perProvider.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    SectionHeader("Savings vs Cloud Providers")
                }
                items(state.savings.perProvider, key = { it.provider }) { provider ->
                    val monthly = state.savings.monthlyProjection[provider.provider]
                    ProviderSavingsCard(provider = provider, monthlyProjection = monthly)
                }
            }

            // Recent Traces
            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader(
                    title = "Recent Traces (${state.traces.size})",
                )
            }
            if (state.traces.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = JarvisColors.Surface,
                        border = BorderStroke(1.dp, JarvisColors.Border),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timeline,
                                contentDescription = null,
                                tint = JarvisColors.TextMuted,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No traces recorded yet",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Send a chat message to record your first trace.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            } else {
                items(state.traces, key = { it.id.ifBlank { "${it.query}-${it.createdAt}" } }) { trace ->
                    TraceRowCard(
                        trace = trace,
                        onClick = { onTraceClick(trace) },
                    )
                }
            }
        }
    }

    if (state.showResetConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::dismissResetDialog,
            containerColor = JarvisColors.Surface,
            title = { Text("Reset telemetry?", color = JarvisColors.TextPrimary) },
            text = {
                Text(
                    "This clears stored telemetry records on the connected OpenJarvis server.",
                    color = JarvisColors.TextMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmReset) {
                    Text("Reset", color = JarvisColors.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissResetDialog) {
                    Text("Cancel", color = JarvisColors.TextPrimary)
                }
            },
        )
    }
}

@Composable
private fun ProviderSavingsCard(
    provider: ProviderSavings,
    monthlyProjection: Double?,
) {
    val accent = when (provider.provider.lowercase()) {
        "openai" -> JarvisColors.Green
        "anthropic" -> JarvisColors.Amber
        "google" -> JarvisColors.Accent
        else -> JarvisColors.Purple
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(74.dp)
                    .background(accent),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = provider.provider,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = provider.label,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "In ${formatUsd(provider.inputCost)} · Out ${formatUsd(provider.outputCost)}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatUsd(provider.totalCost),
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = JarvisColors.Green,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                        ),
                    )
                    if (monthlyProjection != null && monthlyProjection > 0.0) {
                        Text(
                            text = "${formatUsd(monthlyProjection)}/mo proj.",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TraceRowCard(
    trace: TraceItem,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = trace.query.ifBlank { "(Untitled trace)" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (trace.model.isNotBlank()) {
                        StatusBadge(text = trace.model, color = JarvisColors.Accent)
                    }
                    Text(
                        text = buildList {
                            add(formatDurationMs(trace.durationMs))
                            if (trace.steps.isNotEmpty()) add("${trace.steps.size} steps")
                            if (trace.totalTokens > 0) add("${trace.totalTokens} tok")
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "View trace details",
                tint = JarvisColors.TextMuted,
            )
        }
    }
}
