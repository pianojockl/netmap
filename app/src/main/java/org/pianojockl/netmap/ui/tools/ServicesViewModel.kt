package org.pianojockl.netmap.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.DiscoveredService

data class ServicesUiState(
    val discovering: Boolean = false,
    val services: List<DiscoveredService> = emptyList(),
    val error: String? = null,
    val startedOnce: Boolean = false,
)

class ServicesViewModel(private val repository: NetRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(ServicesUiState())
    val uiState: StateFlow<ServicesUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    fun start() {
        if (_uiState.value.discovering) return
        job?.cancel()
        _uiState.update {
            it.copy(
                discovering = true,
                services = emptyList(),
                error = null,
                startedOnce = true,
            )
        }
        job = viewModelScope.launch {
            try {
                repository.discoverServices().collect { service ->
                    _uiState.update { state ->
                        val filtered = state.services.filterNot {
                            it.name == service.name &&
                                it.type == service.type &&
                                it.host == service.host &&
                                it.port == service.port
                        }
                        state.copy(
                            services = (filtered + service).sortedWith(
                                compareBy({ it.type }, { it.name }),
                            ),
                        )
                    }
                }
                _uiState.update { it.copy(discovering = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        discovering = false,
                        error = e.message ?: e.javaClass.simpleName,
                    )
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _uiState.update { it.copy(discovering = false) }
    }

    override fun onCleared() {
        job?.cancel()
        super.onCleared()
    }
}

class ServicesViewModelFactory(private val repository: NetRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ServicesViewModel::class.java)) {
            return ServicesViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
