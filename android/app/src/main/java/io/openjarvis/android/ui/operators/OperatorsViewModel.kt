package io.openjarvis.android.ui.operators

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.openjarvis.android.data.api.AgentEvent
import io.openjarvis.android.data.api.AgentSocketSignal
import io.openjarvis.android.data.api.LiveEventsConnection
import io.openjarvis.android.data.model.AgentTask
import io.openjarvis.android.data.model.ManagedAgent
import io.openjarvis.android.data.model.RegisteredAgentInfo
import io.openjarvis.android.data.repository.OpenJarvisRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OperatorFilter(val label: String) {
    ALL("All"),
    ACTIVE("Running / Idle"),
    PAUSED("Paused"),
    ERROR("Errors"),
}

data class OperatorsUiState(
    val agents: List<ManagedAgent> = emptyList(),
    val tasksByAgent: Map<String, List<AgentTask>> = emptyMap(),
    val fallbackRegistered: List<RegisteredAgentInfo> = emptyList(),
    val usingFallback: Boolean = false,
    val healthSummary: String? = null,
    val filter: OperatorFilter = OperatorFilter.ALL,
    val expandedAgentIds: Set<String> = emptySet(),
    val busyAgentId: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null,
    val liveConnection: LiveEventsConnection = LiveEventsConnection.Disconnected,
    val recentEvents: List<AgentEvent> = emptyList(),
    val showEventFeed: Boolean = false,
) {
    val filteredAgents: List<ManagedAgent>
        get() = when (filter) {
            OperatorFilter.ALL -> agents
            OperatorFilter.ACTIVE -> agents.filter {
                it.status.lowercase() in setOf("running", "active", "idle", "working")
            }
            OperatorFilter.PAUSED -> agents.filter { it.status.lowercase() == "paused" }
            OperatorFilter.ERROR -> agents.filter {
                it.status.lowercase() in setOf("error", "needs_attention", "failed")
            }
        }
}

/**
 * Pure reducer that applies a live WebSocket [AgentEvent] to an [OperatorsUiState].
 * Returns the updated state plus a flag indicating whether a REST snapshot refresh
 * should follow (e.g., on tick completion or error to fetch authoritative counts/tasks).
 */
internal fun reduceAgentEvent(
    state: OperatorsUiState,
    event: AgentEvent,
    maxFeedItems: Int = 25,
): Pair<OperatorsUiState, Boolean> {
    val updatedFeed = (listOf(event) + state.recentEvents).take(maxFeedItems)
    val targetId = event.agentId
    val shouldRefresh = event.type == AgentEvent.TYPE_TICK_END || event.isError

    val updatedAgents = if (targetId.isNullOrBlank()) {
        state.agents
    } else {
        state.agents.map { agent ->
            if (agent.id != targetId) {
                agent
            } else {
                when (event.type) {
                    AgentEvent.TYPE_TICK_START -> agent.copy(
                        status = "running",
                        currentActivity = "Running tick…",
                    )
                    AgentEvent.TYPE_TOOL_CALL_START,
                    AgentEvent.TYPE_TOOL_CALL_END,
                    AgentEvent.TYPE_INFERENCE_START,
                    AgentEvent.TYPE_INFERENCE_END,
                    AgentEvent.TYPE_CHECKPOINT_SAVED,
                    AgentEvent.TYPE_MESSAGE_RECEIVED,
                    -> agent.copy(
                        status = if (agent.status.equals("paused", ignoreCase = true)) {
                            agent.status
                        } else {
                            "running"
                        },
                        currentActivity = event.displaySummary,
                    )
                    AgentEvent.TYPE_TICK_END -> agent.copy(
                        status = if (agent.status.equals("paused", ignoreCase = true)) {
                            agent.status
                        } else {
                            "idle"
                        },
                        currentActivity = "",
                        totalRuns = agent.totalRuns + 1,
                    )
                    AgentEvent.TYPE_TICK_ERROR -> agent.copy(
                        status = "error",
                        currentActivity = event.displaySummary,
                    )
                    AgentEvent.TYPE_BUDGET_EXCEEDED,
                    AgentEvent.TYPE_STALL_DETECTED,
                    -> agent.copy(
                        status = "needs_attention",
                        currentActivity = event.displaySummary,
                    )
                    else -> agent
                }
            }
        }
    }

    return state.copy(
        agents = updatedAgents,
        recentEvents = updatedFeed,
    ) to shouldRefresh
}

class OperatorsViewModel(
    private val repository: OpenJarvisRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OperatorsUiState())
    val uiState: StateFlow<OperatorsUiState> = _uiState.asStateFlow()

    private var eventsJob: Job? = null
    private var refreshJob: Job? = null

    init {
        refresh()
        viewModelScope.launch {
            repository.ensureInitialized()
            repository.currentSettings
                .map { it.serverUrl.trim() to it.apiKey.trim() }
                .distinctUntilChanged()
                .collect { (url, _) ->
                    if (url.isNotEmpty()) {
                        startEventStream()
                    } else {
                        stopEventStream()
                    }
                }
        }
    }

    fun startEventStream() {
        eventsJob?.cancel()
        eventsJob = viewModelScope.launch {
            repository.observeAgentEvents().collect { signal ->
                when (signal) {
                    is AgentSocketSignal.StateChanged -> {
                        _uiState.update { it.copy(liveConnection = signal.state) }
                    }
                    is AgentSocketSignal.EventReceived -> {
                        var needRefresh = false
                        _uiState.update { state ->
                            val (next, refresh) = reduceAgentEvent(state, signal.event)
                            needRefresh = refresh
                            next
                        }
                        if (needRefresh) {
                            scheduleSilentRefresh()
                        }
                    }
                }
            }
        }
    }

    private fun stopEventStream() {
        eventsJob?.cancel()
        eventsJob = null
        _uiState.update { it.copy(liveConnection = LiveEventsConnection.Disconnected) }
    }

    private fun scheduleSilentRefresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            repository.fetchOperators().onSuccess { snapshot ->
                _uiState.update {
                    it.copy(
                        agents = snapshot.managedAgents,
                        tasksByAgent = snapshot.tasksByAgent,
                        fallbackRegistered = snapshot.registeredFallback,
                        usingFallback = snapshot.usingFallback,
                        healthSummary = snapshot.healthSummary,
                    )
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.fetchOperators()
                .onSuccess { snapshot ->
                    _uiState.update {
                        it.copy(
                            agents = snapshot.managedAgents,
                            tasksByAgent = snapshot.tasksByAgent,
                            fallbackRegistered = snapshot.registeredFallback,
                            usingFallback = snapshot.usingFallback,
                            healthSummary = snapshot.healthSummary,
                            isLoading = false,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to load operators",
                        )
                    }
                }
        }
    }

    fun setFilter(filter: OperatorFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun toggleEventFeed() {
        _uiState.update { it.copy(showEventFeed = !it.showEventFeed) }
    }

    fun clearEventFeed() {
        _uiState.update { it.copy(recentEvents = emptyList()) }
    }

    fun toggleExpanded(agentId: String) {
        _uiState.update { state ->
            val next = if (agentId in state.expandedAgentIds) {
                state.expandedAgentIds - agentId
            } else {
                state.expandedAgentIds + agentId
            }
            state.copy(expandedAgentIds = next)
        }
    }

    fun runAgent(agent: ManagedAgent) {
        performAction(agent.id, "Triggered ${agent.name}") {
            repository.runAgent(agent.id)
        }
    }

    fun pauseOrResume(agent: ManagedAgent) {
        val paused = agent.status.equals("paused", ignoreCase = true)
        performAction(
            agentId = agent.id,
            successMsg = if (paused) "Resumed ${agent.name}" else "Paused ${agent.name}",
        ) {
            if (paused) repository.resumeAgent(agent.id) else repository.pauseAgent(agent.id)
        }
    }

    private fun performAction(
        agentId: String,
        successMsg: String,
        action: suspend () -> Result<Unit>,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyAgentId = agentId, errorMessage = null, feedbackMessage = null) }
            action()
                .onSuccess {
                    _uiState.update { it.copy(feedbackMessage = successMsg) }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.message ?: "Operator action failed")
                    }
                }
            _uiState.update { it.copy(busyAgentId = null) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopEventStream()
        refreshJob?.cancel()
    }

    class Factory(private val repository: OpenJarvisRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            OperatorsViewModel(repository) as T
    }
}
