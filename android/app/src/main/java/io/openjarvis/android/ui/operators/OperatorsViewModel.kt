package io.openjarvis.android.ui.operators

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.openjarvis.android.data.model.AgentTask
import io.openjarvis.android.data.model.ManagedAgent
import io.openjarvis.android.data.model.RegisteredAgentInfo
import io.openjarvis.android.data.repository.OpenJarvisRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

class OperatorsViewModel(
    private val repository: OpenJarvisRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OperatorsUiState())
    val uiState: StateFlow<OperatorsUiState> = _uiState.asStateFlow()

    init {
        refresh()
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

    class Factory(private val repository: OpenJarvisRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            OperatorsViewModel(repository) as T
    }
}
