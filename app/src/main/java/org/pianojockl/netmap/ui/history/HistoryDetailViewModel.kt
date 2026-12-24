package org.pianojockl.netmap.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.data.history.ScanSessionEntity
import org.pianojockl.netmap.domain.DiscoveredDevice

data class HistoryDetailUiState(
    val loading: Boolean = true,
    val session: ScanSessionEntity? = null,
    val devices: List<DiscoveredDevice> = emptyList(),
)

class HistoryDetailViewModel(
    private val repository: NetRepository,
    private val sessionId: Long,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryDetailUiState())
    val uiState: StateFlow<HistoryDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(loading = true) }
        viewModelScope.launch {
            val session = try {
                repository.historySession(sessionId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val devices = try {
                repository.historyDevices(sessionId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            repository.cacheDevices(devices)
            _uiState.update {
                it.copy(
                    loading = false,
                    session = session,
                    devices = devices,
                )
            }
        }
    }
}

class HistoryDetailViewModelFactory(
    private val repository: NetRepository,
    private val sessionId: Long,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HistoryDetailViewModel::class.java)) {
            return HistoryDetailViewModel(repository, sessionId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
