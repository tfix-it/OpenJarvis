package io.openjarvis.android.ui.telemetry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.openjarvis.android.data.model.TraceStep
import io.openjarvis.android.ui.components.SectionHeader
import io.openjarvis.android.ui.components.StatusBadge
import io.openjarvis.android.ui.components.formatDurationMs
import io.openjarvis.android.ui.theme.JarvisColors

@Composable
fun TraceDetailScreen(
    viewModel: TelemetryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trace = state.selectedTrace

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(JarvisColors.Background),
    ) {
        Surface(color = JarvisColors.Surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = JarvisColors.TextPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Trace Detail",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (trace != null && trace.id.isNotBlank()) {
                        Text(
                            text = trace.id,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (state.isLoadingDetail) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 14.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                        color = JarvisColors.Accent,
                    )
                }
            }
        }
        HorizontalDivider(color = JarvisColors.Border)

        if (trace == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No trace selected", style = MaterialTheme.typography.titleMedium)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = JarvisColors.Surface,
                    border = BorderStroke(1.dp, JarvisColors.Border),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("QUERY", style = MaterialTheme.typography.labelSmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = trace.query.ifBlank { "(empty)" },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (trace.model.isNotBlank()) {
                                StatusBadge(trace.model, JarvisColors.Accent)
                            }
                            if (trace.engine.isNotBlank()) {
                                StatusBadge(trace.engine, JarvisColors.Purple)
                            }
                            StatusBadge(formatDurationMs(trace.durationMs), JarvisColors.Green)
                        }
                        if (trace.result.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("RESULT", style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = trace.result,
                                style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader("Execution Steps (${trace.steps.size})")
            }

            if (trace.steps.isEmpty()) {
                item {
                    Text(
                        text = "No step breakdown recorded for this trace.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                itemsIndexed(trace.steps) { index, step ->
                    TraceStepCard(index = index + 1, step = step)
                }
            }
        }
    }
}

@Composable
private fun TraceStepCard(
    index: Int,
    step: TraceStep,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBadge("#$index ${step.stepType.ifBlank { "step" }}", JarvisColors.Accent)
                }
                Text(
                    text = formatDurationMs(step.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            if (!step.error.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = step.error,
                    style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.Red),
                )
            }
            if (step.data.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = step.data.entries.joinToString("\n") { (k, v) -> "$k: $v" }.take(600),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = JarvisColors.TextPrimary,
                    ),
                )
            }
        }
    }
}
