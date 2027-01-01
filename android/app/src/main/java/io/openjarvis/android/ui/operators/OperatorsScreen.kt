package io.openjarvis.android.ui.operators

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import io.openjarvis.android.data.api.AgentEvent
import io.openjarvis.android.data.api.LiveEventsConnection
import io.openjarvis.android.data.model.AgentTask
import io.openjarvis.android.data.model.ManagedAgent
import io.openjarvis.android.data.model.RegisteredAgentInfo
import io.openjarvis.android.ui.components.ErrorBanner
import io.openjarvis.android.ui.components.SectionHeader
import io.openjarvis.android.ui.components.StatusBadge
import io.openjarvis.android.ui.components.formatNumberCompact
import io.openjarvis.android.ui.theme.JarvisColors
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OperatorsScreen(
    viewModel: OperatorsViewModel,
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
                        text = "Operators & Tasks",
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp),
                    )
                    Text(
                        text = state.healthSummary ?: "Persistent scheduled & continuous agents",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LiveStreamPill(
                        connection = state.liveConnection,
                        eventCount = state.recentEvents.size,
                        onClick = viewModel::toggleEventFeed,
                    )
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
                                contentDescription = "Refresh operators",
                                tint = JarvisColors.Accent,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = JarvisColors.Border)

        AnimatedVisibility(visible = state.showEventFeed) {
            LiveEventFeedPanel(
                connection = state.liveConnection,
                events = state.recentEvents,
                agentNames = state.agents.associate { it.id to it.name },
                onClear = viewModel::clearEventFeed,
                onReconnect = viewModel::startEventStream,
            )
        }

        if (!state.usingFallback && state.agents.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OperatorFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { viewModel.setFilter(filter) },
                        label = { Text(filter.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = JarvisColors.AccentDim,
                            selectedLabelColor = JarvisColors.TextPrimary,
                            containerColor = JarvisColors.Surface,
                            labelColor = JarvisColors.TextMuted,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = state.filter == filter,
                            borderColor = JarvisColors.Border,
                            selectedBorderColor = JarvisColors.Accent,
                        ),
                    )
                }
            }
        }

        state.errorMessage?.let { err ->
            ErrorBanner(
                message = err,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        state.feedbackMessage?.let { msg ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                color = JarvisColors.GreenDim.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, JarvisColors.Green.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = msg,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                state.isLoading && state.agents.isEmpty() && state.fallbackRegistered.isEmpty() -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = JarvisColors.Accent)
                        }
                    }
                }
                state.usingFallback -> {
                    item {
                        SectionHeader("Registered Agent Types")
                    }
                    items(state.fallbackRegistered, key = { it.key }) { info ->
                        FallbackAgentCard(info)
                    }
                }
                state.filteredAgents.isEmpty() -> {
                    item {
                        EmptyOperatorsCard(
                            hasAny = state.agents.isNotEmpty(),
                            onRefresh = viewModel::refresh,
                        )
                    }
                }
                else -> {
                    items(state.filteredAgents, key = { it.id }) { agent ->
                        OperatorCard(
                            agent = agent,
                            tasks = state.tasksByAgent[agent.id].orEmpty(),
                            expanded = agent.id in state.expandedAgentIds,
                            busy = state.busyAgentId == agent.id,
                            onToggleExpand = { viewModel.toggleExpanded(agent.id) },
                            onRun = { viewModel.runAgent(agent) },
                            onPauseResume = { viewModel.pauseOrResume(agent) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OperatorCard(
    agent: ManagedAgent,
    tasks: List<AgentTask>,
    expanded: Boolean,
    busy: Boolean,
    onToggleExpand: () -> Unit,
    onRun: () -> Unit,
    onPauseResume: () -> Unit,
) {
    val badgeColor = operatorStatusColor(agent.status)
    val isPaused = agent.status.equals("paused", ignoreCase = true)
    val scheduleText = (agent.config["schedule_type"] as? JsonPrimitive)?.contentOrNull ?: "manual"
    val cronText = (agent.config["schedule"] as? JsonPrimitive)?.contentOrNull
        ?: (agent.config["cron"] as? JsonPrimitive)?.contentOrNull

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SmartToy,
                    contentDescription = null,
                    tint = JarvisColors.Accent,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = agent.name.ifBlank { agent.id },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(agent.agentType.ifBlank { "operator" })
                            append(" · ")
                            append(cronText ?: scheduleText)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusBadge(text = agent.status, color = badgeColor)
            }

            if (agent.currentActivity.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = agent.currentActivity,
                    style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                StatChip("Runs", agent.totalRuns.toString())
                StatChip("Tokens", formatNumberCompact(agent.totalTokens))
                StatChip("Tasks", tasks.size.toString())
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onRun,
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JarvisColors.Accent,
                        contentColor = JarvisColors.Background,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Run", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onPauseResume,
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, JarvisColors.Border),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = JarvisColors.TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPaused) "Resume" else "Pause",
                        fontSize = 12.sp,
                        color = JarvisColors.TextPrimary,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (tasks.isNotEmpty() || agent.summaryMemory.isNotBlank()) {
                    IconButton(onClick = onToggleExpand, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = JarvisColors.TextMuted,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = JarvisColors.Border)
                    Spacer(modifier = Modifier.height(10.dp))
                    if (agent.summaryMemory.isNotBlank()) {
                        Text(
                            text = "MEMORY SUMMARY",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = agent.summaryMemory,
                            style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (tasks.isNotEmpty()) {
                        Text(
                            text = "TASKS (${tasks.size})",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        tasks.forEach { task ->
                            TaskRow(task)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskRow(task: AgentTask) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = JarvisColors.SurfaceElevated,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                StatusBadge(text = task.status, color = operatorStatusColor(task.status))
            }
            if (task.findings.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${task.findings.size} finding(s)",
                    style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.Accent),
                )
            }
        }
    }
}

@Composable
private fun FallbackAgentCard(info: RegisteredAgentInfo) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = JarvisColors.Purple,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info.key,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Text(
                    text = info.`class`,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (info.acceptsTools) {
                StatusBadge(text = "tools", color = JarvisColors.Accent)
            }
        }
    }
}

@Composable
private fun EmptyOperatorsCard(
    hasAny: Boolean,
    onRefresh: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.SmartToy,
                contentDescription = null,
                tint = JarvisColors.TextMuted,
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (hasAny) "No operators match this filter" else "No active operators",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (hasAny) {
                    "Try switching the filter chip above."
                } else {
                    "Create scheduled operators in the OpenJarvis desktop app or CLI to monitor them here."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRefresh,
                border = BorderStroke(1.dp, JarvisColors.Border),
            ) {
                Text("Refresh", color = JarvisColors.Accent)
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    Column {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

private fun operatorStatusColor(status: String): Color = when (status.lowercase()) {
    "running", "active", "working", "completed", "done" -> JarvisColors.Green
    "idle", "pending", "queued" -> JarvisColors.Accent
    "paused" -> JarvisColors.Amber
    "error", "failed", "needs_attention" -> JarvisColors.Red
    else -> JarvisColors.TextMuted
}

@Composable
private fun LiveStreamPill(
    connection: LiveEventsConnection,
    eventCount: Int,
    onClick: () -> Unit,
) {
    val (dotColor, label) = when (connection) {
        is LiveEventsConnection.Live -> JarvisColors.Green to if (eventCount > 0) "Live ($eventCount)" else "Live"
        is LiveEventsConnection.Connecting -> JarvisColors.Amber to "Sync…"
        is LiveEventsConnection.Reconnecting -> JarvisColors.Amber to "Retry #${connection.attempt}"
        is LiveEventsConnection.Disconnected -> JarvisColors.TextMuted to "Stream"
    }
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        color = JarvisColors.SurfaceElevated,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(50),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = JarvisColors.TextPrimary,
                    fontSize = 10.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LiveEventFeedPanel(
    connection: LiveEventsConnection,
    events: List<AgentEvent>,
    agentNames: Map<String, String>,
    onClear: () -> Unit,
    onReconnect: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = JarvisColors.Surface,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = when (connection) {
                        is LiveEventsConnection.Live -> "LIVE EVENTS · /v1/agents/events"
                        is LiveEventsConnection.Connecting -> "CONNECTING TO EVENT STREAM…"
                        is LiveEventsConnection.Reconnecting -> "RECONNECTING${connection.reason?.let { " · $it" }.orEmpty()}"
                        is LiveEventsConnection.Disconnected -> "EVENT STREAM OFFLINE"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.Accent),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (connection !is LiveEventsConnection.Live) {
                        TextButton(onClick = onReconnect) {
                            Text("Reconnect", fontSize = 11.sp, color = JarvisColors.Accent)
                        }
                    }
                    if (events.isNotEmpty()) {
                        IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.ClearAll,
                                contentDescription = "Clear event feed",
                                tint = JarvisColors.TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (events.isEmpty()) {
                Text(
                    text = "Listening for operator ticks, tool calls, and inference events…",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    events.take(6).forEach { event ->
                        val color = when {
                            event.isError -> JarvisColors.Red
                            event.type == AgentEvent.TYPE_TICK_START -> JarvisColors.Green
                            event.type == AgentEvent.TYPE_TOOL_CALL_START -> JarvisColors.Purple
                            else -> JarvisColors.Accent
                        }
                        val who = event.agentId?.let { id -> agentNames[id] ?: id }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(color, CircleShape),
                            )
                            Text(
                                text = buildString {
                                    if (!who.isNullOrBlank()) append("[$who] ")
                                    append(event.displaySummary)
                                },
                                style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (event.timestamp > 0.0) {
                                Text(
                                    text = formatEventClock(event.timestamp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = JarvisColors.Border)
}

private fun formatEventClock(epochSeconds: Double): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date((epochSeconds * 1000.0).toLong()))
