package io.openjarvis.android.ui.telemetry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.openjarvis.android.data.model.SavingsResponse
import io.openjarvis.android.data.model.TelemetryEnergyResponse
import io.openjarvis.android.data.model.TelemetryStatsResponse
import io.openjarvis.android.data.model.TraceItem
import io.openjarvis.android.data.repository.OpenJarvisRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TelemetryUiState(
    val stats: TelemetryStatsResponse = TelemetryStatsResponse(),
    val energy: TelemetryEnergyResponse = TelemetryEnergyResponse(),
    val savings: SavingsResponse = SavingsResponse(),
    val traces: List<TraceItem> = emptyList(),
    val selectedTrace: TraceItem? = null,
    val isLoading: Boolean = false,
    val isLoadingDetail: Boolean = false,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null,
    val showResetConfirm: Boolean = false,
)

class TelemetryViewModel(
    private val repository: OpenJarvisRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TelemetryUiState())
    val uiState: StateFlow<TelemetryUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.fetchTelemetry(traceLimit = 30)
                .onSuccess { snapshot ->
                    _uiState.update {
                        it.copy(
                            stats = snapshot.stats,
                            energy = snapshot.energy,
                            savings = snapshot.savings,
                            traces = snapshot.traces,
                            isLoading = false,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to load telemetry",
                        )
                    }
                }
        }
    }

    fun openTrace(trace: TraceItem) {
        _uiState.update { it.copy(selectedTrace = trace, isLoadingDetail = true) }
        if (trace.id.isBlank()) {
            _uiState.update { it.copy(isLoadingDetail = false) }
            return
        }
        viewModelScope.launch {
            repository.fetchTraceDetail(trace.id)
                .onSuccess { full ->
                    _uiState.update { it.copy(selectedTrace = full, isLoadingDetail = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingDetail = false) }
                }
        }
    }

    fun showResetDialog() {
        _uiState.update { it.copy(showResetConfirm = true) }
    }

    fun dismissResetDialog() {
        _uiState.update { it.copy(showResetConfirm = false) }
    }

    fun confirmReset() {
        viewModelScope.launch {
            _uiState.update { it.copy(showResetConfirm = false, isLoading = true, errorMessage = null) }
            repository.resetTelemetry()
                .onSuccess { cleared ->
                    _uiState.update { it.copy(feedbackMessage = "Cleared $cleared telemetry record(s)") }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to reset telemetry",
                        )
                    }
                }
        }
    }

    class Factory(private val repository: OpenJarvisRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            TelemetryViewModel(repository) as T
    }
}
