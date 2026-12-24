package org.pianojockl.netmap.ui.scan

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
import org.pianojockl.netmap.data.LocalNetworkBlockedException
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.DiscoveredDevice
import org.pianojockl.netmap.domain.IpUtils
import org.pianojockl.netmap.domain.NetworkSnapshot
import org.pianojockl.netmap.domain.ScanProgress
import org.pianojockl.netmap.domain.TargetError
import org.pianojockl.netmap.domain.TargetParseResult

data class ScanUiState(
    val network: NetworkSnapshot = NetworkSnapshot(),
    val target: String = "",
    val targetError: TargetError? = null,
    val scanning: Boolean = false,
    val progress: ScanProgress = ScanProgress(),
    val devices: List<DiscoveredDevice> = emptyList(),
    val error: String? = null,
    val networkBlocked: Boolean = false,
    val completed: Boolean = false,
    val savedToHistory: Boolean = false,
    val scanId: Long = 0L,
)

class ScanViewModel(private val repository: NetRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var networkJob: Job? = null
    private var lastAutoTarget: String? = null
    private var nextScanId: Long = 0L

    init {
        observeNetwork()
    }

    private fun observeNetwork() {
        networkJob?.cancel()
        networkJob = viewModelScope.launch {
            try {
                repository.observeNetwork().collect { snapshot ->
                    applyNetworkSnapshot(snapshot)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                applyNetworkSnapshot(repository.networkSnapshot())
            }
        }
    }

    fun refreshNetwork() {
        applyNetworkSnapshot(repository.networkSnapshot())
    }

    private fun applyNetworkSnapshot(snapshot: NetworkSnapshot) {
        _uiState.update { current ->
            val auto = snapshot.cidr ?: DEFAULT_NETWORK
            val newTarget = if (current.target.isBlank() || current.target == lastAutoTarget) {
                auto
            } else {
                current.target
            }
            lastAutoTarget = auto
            current.copy(network = snapshot, target = newTarget, targetError = null)
        }
    }

    fun setTargetToCurrentNetwork() {
        val snapshot = repository.networkSnapshot()
        val auto = snapshot.cidr ?: DEFAULT_NETWORK
        lastAutoTarget = auto
        _uiState.update { it.copy(network = snapshot, target = auto, targetError = null) }
    }

    fun onTargetChange(value: String) {
        _uiState.update { it.copy(target = value, targetError = null, error = null) }
    }

    fun startScan() {
        if (_uiState.value.scanning) return
        val target = _uiState.value.target
        val parsed = IpUtils.parseTarget(target)
        val success = parsed as? TargetParseResult.Success
        if (success == null) {
            _uiState.update {
                it.copy(targetError = (parsed as TargetParseResult.Failure).error)
            }
            return
        }

        scanJob?.cancel()
        val scanId = ++nextScanId
        _uiState.update {
            it.copy(
                scanning = true,
                scanId = scanId,
                targetError = null,
                error = null,
                networkBlocked = false,
                progress = ScanProgress(0, success.range.size, 0),
                devices = emptyList(),
                completed = false,
                savedToHistory = false,
            )
        }
        scanJob = viewModelScope.launch {
            try {
                val result = repository.scanNetwork(
                    target = success.normalized,
                    onProgress = { progress ->
                        _uiState.update { state ->
                            if (state.scanning && state.scanId == scanId) {
                                state.copy(
                                    progress = progress.copy(
                                        found = maxOf(progress.found, state.devices.size),
                                    ),
                                )
                            } else {
                                state
                            }
                        }
                    },
                    onDevice = { device ->
                        _uiState.update { state ->
                            if (!state.scanning || state.scanId != scanId) {
                                state
                            } else {
                                val updated = (state.devices.filterNot { it.ip == device.ip } + device)
                                    .sortedBy { IpUtils.ipToLong(it.ip) ?: 0L }
                                state.copy(
                                    devices = updated,
                                    progress = state.progress.copy(found = updated.size),
                                )
                            }
                        }
                    },
                )
                _uiState.update { state ->
                    if (!state.scanning || state.scanId != scanId) {
                        state
                    } else {
                        val networkBlocked = result.devices.isEmpty() && state.network.vpnActive
                        state.copy(
                            scanning = false,
                            completed = true,
                            savedToHistory = true,
                            networkBlocked = networkBlocked,
                            devices = result.devices.sortedBy { IpUtils.ipToLong(it.ip) ?: 0L },
                            progress = state.progress.copy(
                                scanned = state.progress.total,
                                found = result.devices.size,
                            ),
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LocalNetworkBlockedException) {
                _uiState.update { state ->
                    if (!state.scanning || state.scanId != scanId) {
                        state
                    } else {
                        state.copy(
                            scanning = false,
                            networkBlocked = true,
                            error = null,
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    if (!state.scanning || state.scanId != scanId) {
                        state
                    } else {
                        state.copy(
                            scanning = false,
                            error = e.message ?: e.javaClass.simpleName,
                        )
                    }
                }
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update { it.copy(scanning = false) }
    }

    companion object {
        private const val DEFAULT_NETWORK = "192.168.1.0/24"
    }
}

class ScanViewModelFactory(private val repository: NetRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ScanViewModel::class.java)) {
            return ScanViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
