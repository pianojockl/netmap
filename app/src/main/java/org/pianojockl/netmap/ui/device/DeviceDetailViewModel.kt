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
import org.pianojockl.netmap.data.LocalNetworkBlockedException
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.DiscoveredDevice
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.PingSummary
import org.pianojockl.netmap.domain.PortListError
import org.pianojockl.netmap.domain.PortListException
import org.pianojockl.netmap.domain.PortPreset
import org.pianojockl.netmap.domain.PortProtocol
import org.pianojockl.netmap.domain.PortSpec
import org.pianojockl.netmap.domain.PortState

data class DeviceDetailUiState(
    val device: DiscoveredDevice,
    val preset: PortPreset = PortPreset.TOP_20,
    val customPorts: String = "",
    val protocol: PortProtocol = PortProtocol.TCP,
    val portError: PortListError? = null,
    val portScanning: Boolean = false,
    val portsScanned: Int = 0,
    val portsTotal: Int = 0,
    val scanElapsedMs: Long = 0L,
    val portsPerSecond: Int = 0,
    val portResults: List<OpenPort> = emptyList(),
    val scannedOnce: Boolean = false,
    val error: String? = null,
    val networkBlocked: Boolean = false,
    val enriching: Boolean = false,
    val pingSummary: PingSummary? = null,
    val pingRunning: Boolean = false,
    val pingError: String? = null,
    val wolSending: Boolean = false,
    val wolResult: Boolean? = null,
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
    private var pingJob: Job? = null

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

    fun onProtocolChange(protocol: PortProtocol) {
        if (_uiState.value.portScanning) return
        _uiState.update {
            it.copy(
                protocol = protocol,
                portError = null,
                error = null,
                portResults = emptyList(),
                scannedOnce = false,
                portsScanned = 0,
                portsTotal = 0,
                scanElapsedMs = 0L,
                portsPerSecond = 0,
            )
        }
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
        if (state.protocol == PortProtocol.UDP && ports.size > PortSpec.UDP_MAX_PORTS) {
            _uiState.update { it.copy(portError = PortListError.UDP_TOO_MANY) }
            return
        }

        portJob?.cancel()
        val startNanos = System.nanoTime()
        _uiState.update {
            it.copy(
                portScanning = true,
                portError = null,
                error = null,
                networkBlocked = false,
                portResults = emptyList(),
                portsScanned = 0,
                portsTotal = ports.size,
                scanElapsedMs = 0L,
                portsPerSecond = 0,
                scannedOnce = false,
            )
        }
        portJob = viewModelScope.launch {
            try {
                val results = repository.scanPorts(
                    ip = ip,
                    ports = ports,
                    protocol = state.protocol,
                    onProgress = { scanned, total ->
                        val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)
                        val rate = if (elapsedMs > 0L) ((scanned * 1000L) / elapsedMs).toInt() else 0
                        _uiState.update { current ->
                            if (current.portScanning) {
                                current.copy(
                                    portsScanned = scanned,
                                    portsTotal = total,
                                    scanElapsedMs = elapsedMs,
                                    portsPerSecond = rate,
                                )
                            } else {
                                current
                            }
                        }
                    },
                    onResult = { port ->
                        _uiState.update { current ->
                            if (!current.portScanning) {
                                current
                            } else {
                                val updated = (current.portResults.filterNot {
                                    it.port == port.port && it.protocol == port.protocol
                                } + port).sortedBy { it.port }
                                current.copy(portResults = updated)
                            }
                        }
                    },
                )
                _uiState.update { current ->
                    val open = results.filter { it.state == PortState.OPEN }.map { it.port }
                    val mergedOpenPorts = if (state.protocol == PortProtocol.TCP) {
                        open
                    } else {
                        (current.device.openPorts + open).distinct().sorted()
                    }
                    current.copy(
                        portScanning = false,
                        scannedOnce = true,
                        portResults = results.sortedBy { it.port },
                        device = current.device.copy(openPorts = mergedOpenPorts),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LocalNetworkBlockedException) {
                _uiState.update {
                    it.copy(
                        portScanning = false,
                        networkBlocked = true,
                        error = null,
                    )
                }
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

    fun runPing() {
        if (_uiState.value.pingRunning) return
        pingJob?.cancel()
        _uiState.update {
            it.copy(
                pingRunning = true,
                pingSummary = null,
                pingError = null,
            )
        }
        pingJob = viewModelScope.launch {
            try {
                val summary = repository.ping(ip) { progress ->
                    _uiState.update { state ->
                        if (state.pingRunning) state.copy(pingSummary = progress) else state
                    }
                }
                _uiState.update { state ->
                    if (state.pingRunning) {
                        state.copy(pingRunning = false, pingSummary = summary)
                    } else {
                        state
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LocalNetworkBlockedException) {
                _uiState.update { state ->
                    if (state.pingRunning) {
                        state.copy(
                            pingRunning = false,
                            networkBlocked = true,
                            pingError = null,
                        )
                    } else {
                        state
                    }
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    if (state.pingRunning) {
                        state.copy(
                            pingRunning = false,
                            pingError = e.message ?: e.javaClass.simpleName,
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun wakeOnLan() {
        val mac = _uiState.value.device.mac ?: return
        if (_uiState.value.wolSending) return
        _uiState.update { it.copy(wolSending = true, wolResult = null) }
        viewModelScope.launch {
            val result = repository.wakeOnLan(mac)
            if (result.exceptionOrNull() is LocalNetworkBlockedException) {
                _uiState.update {
                    it.copy(
                        wolSending = false,
                        wolResult = null,
                        networkBlocked = true,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        wolSending = false,
                        wolResult = result.isSuccess,
                    )
                }
            }
        }
    }

    fun clearWolResult() {
        _uiState.update { it.copy(wolResult = null) }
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
