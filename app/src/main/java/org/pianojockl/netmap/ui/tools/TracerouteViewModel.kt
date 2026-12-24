package org.pianojockl.netmap.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.TracerouteHop
import java.net.InetAddress

data class TracerouteUiState(
    val target: String = "",
    val running: Boolean = false,
    val hops: List<TracerouteHop> = emptyList(),
    val resolvedIp: String? = null,
    val targetError: Boolean = false,
    val unknownHost: Boolean = false,
    val error: String? = null,
    val finished: Boolean = false,
    val maxHops: Int = 30,
    val timeoutSeconds: Int = 1,
    val accurate: Boolean = false,
)

class TracerouteViewModel(
    private val repository: NetRepository,
    initialTarget: String = "",
) : ViewModel() {
    private val _uiState = MutableStateFlow(TracerouteUiState(target = initialTarget))
    val uiState: StateFlow<TracerouteUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    fun onTargetChange(value: String) {
        _uiState.update { it.copy(target = value, targetError = false, unknownHost = false, error = null) }
    }

    fun onMaxHopsChange(value: Int) {
        if (_uiState.value.running) return
        _uiState.update { it.copy(maxHops = value.coerceIn(1, 64)) }
    }

    fun onTimeoutChange(value: Int) {
        if (_uiState.value.running) return
        _uiState.update { it.copy(timeoutSeconds = value.coerceIn(1, 10)) }
    }

    fun onAccurateChange(value: Boolean) {
        if (_uiState.value.running) return
        _uiState.update { it.copy(accurate = value) }
    }

    fun start() {
        if (_uiState.value.running) return
        val target = _uiState.value.target.trim()
        if (target.isEmpty()) {
            _uiState.update { it.copy(targetError = true) }
            return
        }
        val maxHops = _uiState.value.maxHops
        val timeoutSeconds = _uiState.value.timeoutSeconds
        val probesPerHop = if (_uiState.value.accurate) 3 else 1
        job?.cancel()
        _uiState.update {
            it.copy(
                running = true,
                hops = emptyList(),
                resolvedIp = null,
                targetError = false,
                unknownHost = false,
                error = null,
                finished = false,
            )
        }
        job = viewModelScope.launch {
            try {
                val resolved = withContext(Dispatchers.IO) {
                    runCatching { InetAddress.getByName(target).hostAddress }.getOrNull()
                }
                if (resolved == null) {
                    _uiState.update { it.copy(running = false, unknownHost = true) }
                    return@launch
                }
                _uiState.update { it.copy(resolvedIp = resolved) }
                repository.traceroute(
                    target = target,
                    maxHops = maxHops,
                    timeoutSeconds = timeoutSeconds,
                    probesPerHop = probesPerHop,
                ) { hop ->
                    _uiState.update { state ->
                        if (!state.running) {
                            state
                        } else {
                            val updated = (state.hops.filterNot { it.ttl == hop.ttl } + hop)
                                .sortedBy { it.ttl }
                            state.copy(hops = updated)
                        }
                    }
                }
                _uiState.update { it.copy(running = false, finished = true) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(running = false, error = e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _uiState.update { it.copy(running = false) }
    }
}

class TracerouteViewModelFactory(
    private val repository: NetRepository,
    private val initialTarget: String,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TracerouteViewModel::class.java)) {
            return TracerouteViewModel(repository, initialTarget) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
