package org.pianojockl.netmap.ui.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.DiscoveredDevice
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.PortListError
import org.pianojockl.netmap.domain.PortListException
import org.pianojockl.netmap.domain.PortPreset
import org.pianojockl.netmap.domain.PortSpec

data class DeviceDetailUiState(
    val device: DiscoveredDevice,
    val preset: PortPreset = PortPreset.TOP_20,
    val customPorts: String = "",
    val portError: PortListError? = null,
    val portScanning: Boolean = false,
    val portsScanned: Int = 0,
    val portsTotal: Int = 0,
    val openPorts: List<OpenPort> = emptyList(),
    val scannedOnce: Boolean = false,
    val error: String? = null,
    val enriching: Boolean = false,
)

class DeviceDetailViewModel(
    private val repository: NetRepository,
    private val ip: String,
    defaultPreset: PortPreset,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        DeviceDetailUiState(
            device = repository.cachedDevice(ip) ?: DiscoveredDevice(ip = ip),
            preset = defaultPreset,
        ),
    )
    val uiState: StateFlow<DeviceDetailUiState> = _uiState.asStateFlow()

    private var portJob: Job? = null

    init {
        refreshInfo()
    }

    fun refreshInfo() {
        if (_uiState.value.enriching) return
        _uiState.update { it.copy(enriching = true) }
        viewModelScope.launch {
            val updated = runCatching { repository.enrichDevice(ip) }.getOrNull()
            _uiState.update { state ->
                state.copy(
                    device = updated ?: state.device,
                    enriching = false,
                )
            }
        }
    }

    fun onPresetChange(preset: PortPreset) {
        _uiState.update { it.copy(preset = preset, portError = null, error = null) }
    }

    fun onCustomPortsChange(value: String) {
        _uiState.update { it.copy(customPorts = value, portError = null, error = null) }
    }

    fun startPortScan() {
        if (_uiState.value.portScanning) return
        val state = _uiState.value
        val ports = PortSpec.portsForPreset(state.preset, state.customPorts).getOrElse { error ->
            val reason = (error as? PortListException)?.reason ?: PortListError.INVALID
            _uiState.update { it.copy(portError = reason) }
            return
        }

        portJob?.cancel()
        _uiState.update {
            it.copy(
                portScanning = true,
                portError = null,
                error = null,
                openPorts = emptyList(),
                portsScanned = 0,
                portsTotal = ports.size,
                scannedOnce = false,
            )
        }
        portJob = viewModelScope.launch {
            try {
                val open = repository.scanPorts(
                    ip = ip,
                    ports = ports,
                    onProgress = { scanned, total ->
                        _uiState.update { current ->
                            if (current.portScanning) {
                                current.copy(portsScanned = scanned, portsTotal = total)
                            } else {
                                current
                            }
                        }
                    },
                    onOpenPort = { port ->
                        _uiState.update { current ->
                            if (!current.portScanning) {
                                current
                            } else {
                                val updated = (current.openPorts.filterNot { it.port == port.port } + port)
                                    .sortedBy { it.port }
                                current.copy(openPorts = updated)
                            }
                        }
                    },
                )
                _uiState.update { current ->
                    current.copy(
                        portScanning = false,
                        scannedOnce = true,
                        openPorts = open.sortedBy { it.port },
                        device = current.device.copy(openPorts = open.map { it.port }),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        portScanning = false,
                        error = e.message ?: e.javaClass.simpleName,
                    )
                }
            }
        }
    }

    fun stopPortScan() {
        portJob?.cancel()
        portJob = null
        _uiState.update { it.copy(portScanning = false) }
    }
}

class DeviceDetailViewModelFactory(
    private val repository: NetRepository,
    private val ip: String,
    private val defaultPreset: PortPreset,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DeviceDetailViewModel::class.java)) {
            return DeviceDetailViewModel(repository, ip, defaultPreset) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
