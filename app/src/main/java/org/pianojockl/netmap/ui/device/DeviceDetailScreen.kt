package org.pianojockl.netmap.ui.device

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.pianojockl.netmap.R
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.DeviceFingerprinter
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.PortListError
import org.pianojockl.netmap.domain.PortPreset
import org.pianojockl.netmap.domain.PortProtocol
import org.pianojockl.netmap.domain.PortSpec
import org.pianojockl.netmap.domain.PortState
import org.pianojockl.netmap.ui.components.DetailScaffold
import org.pianojockl.netmap.ui.components.ErrorCard
import org.pianojockl.netmap.ui.components.InfoRow
import org.pianojockl.netmap.ui.components.LocalNetworkPermissionCard
import org.pianojockl.netmap.ui.components.PillBadge
import org.pianojockl.netmap.ui.components.SectionTitle
import org.pianojockl.netmap.ui.components.copyToClipboard
import org.pianojockl.netmap.ui.components.rememberLocalNetworkPermissionState

@Composable
fun DeviceDetailScreen(
    repository: NetRepository,
    ip: String,
    defaultPreset: PortPreset,
    onBack: () -> Unit,
    onTraceroute: (String) -> Unit,
    viewModel: DeviceDetailViewModel = viewModel(
        factory = DeviceDetailViewModelFactory(repository, ip, defaultPreset),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val permissionState = rememberLocalNetworkPermissionState()
    val copiedMessage = stringResource(R.string.copied)
    val wolSuccess = stringResource(R.string.device_wol_success)
    val wolError = stringResource(R.string.device_wol_error)
    var selectedPort by remember { mutableStateOf<OpenPort?>(null) }

    val copyAction: (String, String) -> Unit = remember(context, copiedMessage) {
        { label, text ->
            copyToClipboard(context, label, text)
            Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(state.wolResult) {
        state.wolResult?.let { success ->
            Toast.makeText(context, if (success) wolSuccess else wolError, Toast.LENGTH_SHORT).show()
            viewModel.clearWolResult()
        }
    }

    val displayedPorts = remember(state.portResults) {
        state.portResults
            .filter { it.protocol == PortProtocol.TCP || it.state == PortState.OPEN }
            .sortedBy { it.port }
    }
    val udpOpen = state.portResults.count { it.state == PortState.OPEN }
    val udpOpenOrFiltered = state.portResults.count { it.state == PortState.OPEN_OR_FILTERED }
    val udpClosed = state.portResults.count { it.state == PortState.CLOSED }
    val udpTimeout = state.portResults.count { it.state == PortState.TIMEOUT }
    val fingerprint = remember(state.device.hostname, state.device.openPorts, state.portResults) {
        val openResults = state.portResults.filter { it.state == PortState.OPEN }
        DeviceFingerprinter.infer(
            hostname = state.device.hostname ?: state.device.vendor,
            openPorts = (state.device.openPorts + openResults.map { it.port }).distinct(),
            banners = openResults.mapNotNull { result ->
                result.banner?.let { banner -> result.port to banner }
            }.toMap(),
        )
    }

    DetailScaffold(
        title = stringResource(R.string.device_title),
        onBack = onBack,
        actions = {
            if (state.enriching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                IconButton(onClick = viewModel::refreshInfo) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.device_refresh),
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!permissionState.granted) {
                item {
                    LocalNetworkPermissionCard(state = permissionState)
                }
            }
            if (state.networkBlocked) {
                item {
                    ErrorCard(message = stringResource(R.string.vpn_scan_blocked))
                }
            }
            item {
                DeviceHeaderCard(
                    state = state,
                    fingerprint = fingerprint,
                    onCopyIp = { copyAction("ip", state.device.ip) },
                    onCopyMac = { state.device.mac?.let { copyAction("mac", it) } },
                    onCopyHostname = { state.device.hostname?.let { copyAction("hostname", it) } },
                )
            }
            item {
                PingCard(
                    state = state,
                    enabled = permissionState.granted,
                    onStart = viewModel::runPing,
                )
            }
            if (state.device.mac != null) {
                item {
                    WolCard(
                        state = state,
                        enabled = permissionState.granted,
                        onSend = viewModel::wakeOnLan,
                    )
                }
            }
            item {
                FilledTonalButton(
                    onClick = { onTraceroute(ip) },
                    enabled = permissionState.granted,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Route,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.device_traceroute))
                }
            }
            item {
                PortScanCard(
                    state = state,
                    enabled = permissionState.granted,
                    onPresetChange = viewModel::onPresetChange,
                    onProtocolChange = viewModel::onProtocolChange,
                    onCustomPortsChange = viewModel::onCustomPortsChange,
                    onStart = viewModel::startPortScan,
                    onStop = viewModel::stopPortScan,
                )
            }
            state.error?.let { message ->
                item {
                    ErrorCard(message = stringResource(R.string.device_scan_error, message))
                }
            }
            if (state.scannedOnce) {
                item {
                    SectionTitle(
                        title = stringResource(R.string.device_port_open_title, displayedPorts.size),
                    )
                }
                if (state.protocol == PortProtocol.UDP) {
                    item {
                        Text(
                            text = stringResource(
                                R.string.device_udp_summary,
                                udpOpen,
                                udpOpenOrFiltered,
                                udpClosed,
                                udpTimeout,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (displayedPorts.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.device_port_none),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(displayedPorts, key = { "${it.protocol}-${it.port}" }) { port ->
                        PortRow(port = port, onClick = { selectedPort = port })
                    }
                }
            }
        }
    }

    selectedPort?.let { port ->
        PortActionsDialog(
            host = ip,
            port = port,
            onDismiss = { selectedPort = null },
            onCopy = { label, text -> copyAction(label, text) },
            onOpenUrl = { url ->
                selectedPort = null
                runCatching { uriHandler.openUri(url) }
            },
        )
    }
}

@Composable
private fun DeviceHeaderCard(
    state: DeviceDetailUiState,
    fingerprint: String?,
    onCopyIp: () -> Unit,
    onCopyMac: () -> Unit,
    onCopyHostname: () -> Unit,
) {
    val device = state.device
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (device.isGateway) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (device.isGateway) Icons.Filled.Router else Icons.Filled.DevicesOther,
                        contentDescription = null,
                        tint = if (device.isGateway) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.ip,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = device.hostname ?: device.vendor ?: fingerprint
                            ?: stringResource(R.string.device_unknown),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (device.isGateway) {
                    PillBadge(
                        text = stringResource(R.string.scan_gateway_badge),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            InfoRow(
                icon = Icons.Filled.Dns,
                label = stringResource(R.string.device_hostname),
                value = device.hostname ?: stringResource(R.string.device_unknown),
            )
            InfoRow(
                icon = Icons.Filled.SettingsEthernet,
                label = stringResource(R.string.device_mac),
                value = device.mac ?: stringResource(R.string.device_unknown),
            )
            InfoRow(
                icon = Icons.Filled.DevicesOther,
                label = stringResource(R.string.device_vendor),
                value = device.vendor ?: fingerprint
                    ?: stringResource(R.string.scan_unknown_vendor),
            )
            InfoRow(
                icon = Icons.Filled.Timer,
                label = stringResource(R.string.device_latency),
                value = device.latencyMs?.let { stringResource(R.string.device_port_latency, it) }
                    ?: stringResource(R.string.device_unknown),
            )
            if (device.openPorts.isNotEmpty()) {
                InfoRow(
                    icon = Icons.Filled.Search,
                    label = stringResource(R.string.device_ports),
                    value = device.openPorts.joinToString(", "),
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    CopyButton(label = stringResource(R.string.device_copy_ip), onClick = onCopyIp)
                }
                if (device.mac != null) {
                    item {
                        CopyButton(label = stringResource(R.string.device_copy_mac), onClick = onCopyMac)
                    }
                }
                if (device.hostname != null) {
                    item {
                        CopyButton(label = stringResource(R.string.device_copy_hostname), onClick = onCopyHostname)
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(label)
    }
}

@Composable
private fun PingCard(
    state: DeviceDetailUiState,
    enabled: Boolean,
    onStart: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.device_ping_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (state.pingRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            state.pingSummary?.let { summary ->
                if (state.pingRunning) {
                    Text(
                        text = stringResource(R.string.device_ping_progress, summary.sent, 5),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (summary.sent > 0) {
                    Text(
                        text = stringResource(
                            R.string.device_ping_packets,
                            summary.received,
                            summary.sent,
                            summary.packetLossPercent,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.device_ping_latency,
                            latencyText(summary.minMs),
                            latencyText(summary.avgMs),
                            latencyText(summary.maxMs),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.pingError?.let { message ->
                Text(
                    text = stringResource(R.string.device_ping_error, message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            OutlinedButton(
                onClick = onStart,
                enabled = enabled && !state.pingRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (state.pingRunning) {
                        stringResource(R.string.device_ping_running)
                    } else {
                        stringResource(R.string.device_ping_start)
                    },
                )
            }
        }
    }
}

@Composable
private fun latencyText(valueMs: Long?): String =
    valueMs?.let { stringResource(R.string.scan_latency, it) }
        ?: stringResource(R.string.device_ping_waiting)

@Composable
private fun WolCard(
    state: DeviceDetailUiState,
    enabled: Boolean,
    onSend: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.device_wol_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.device_wol_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onSend,
                enabled = enabled && !state.wolSending,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.wolSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.device_wol_sending))
                } else {
                    Text(stringResource(R.string.device_wol_button))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortScanCard(
    state: DeviceDetailUiState,
    enabled: Boolean,
    onPresetChange: (PortPreset) -> Unit,
    onProtocolChange: (PortProtocol) -> Unit,
    onCustomPortsChange: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val portErrorText = state.portError?.let { error ->
        when (error) {
            PortListError.EMPTY, PortListError.INVALID -> stringResource(R.string.device_port_invalid)
            PortListError.TOO_MANY -> stringResource(R.string.device_port_too_many)
            PortListError.UDP_TOO_MANY -> stringResource(
                R.string.device_udp_too_many,
                PortSpec.UDP_MAX_PORTS,
            )
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle(title = stringResource(R.string.device_port_scan_title))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PortProtocol.entries.toList(), key = { it.name }) { protocol ->
                    FilterChip(
                        selected = state.protocol == protocol,
                        onClick = { onProtocolChange(protocol) },
                        enabled = !state.portScanning,
                        label = {
                            Text(
                                stringResource(
                                    when (protocol) {
                                        PortProtocol.TCP -> R.string.device_protocol_tcp
                                        PortProtocol.UDP -> R.string.device_protocol_udp
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            if (state.protocol == PortProtocol.UDP) {
                Text(
                    text = stringResource(R.string.device_udp_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PortPreset.entries.toList(), key = { it.name }) { preset ->
                    FilterChip(
                        selected = state.preset == preset,
                        onClick = { onPresetChange(preset) },
                        enabled = !state.portScanning,
                        label = { Text(presetLabel(preset)) },
                    )
                }
            }
            if (state.preset == PortPreset.FULL) {
                Text(
                    text = stringResource(R.string.device_port_full_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.preset == PortPreset.CUSTOM) {
                OutlinedTextField(
                    value = state.customPorts,
                    onValueChange = onCustomPortsChange,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.portScanning,
                    singleLine = true,
                    isError = portErrorText != null,
                    label = { Text(stringResource(R.string.device_port_custom)) },
                    placeholder = { Text(stringResource(R.string.device_port_custom_hint)) },
                    supportingText = if (portErrorText != null) {
                        { Text(portErrorText) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                )
            } else if (portErrorText != null) {
                Text(
                    text = portErrorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.portScanning) {
                val fraction = if (state.portsTotal > 0) {
                    state.portsScanned.toFloat() / state.portsTotal.toFloat()
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(
                        R.string.device_port_progress,
                        state.portsScanned,
                        state.portsTotal,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.device_port_progress_detail,
                        state.scanElapsedMs / 1000L,
                        state.portsPerSecond,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.device_port_stop))
                }
            } else {
                Button(
                    onClick = onStart,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (state.scannedOnce) {
                            stringResource(R.string.device_port_rescan)
                        } else {
                            stringResource(R.string.device_port_start)
                        },
                    )
                }
                if (!state.scannedOnce) {
                    Text(
                        text = stringResource(R.string.device_port_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PortRow(
    port: OpenPort,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.action_open),
                onClick = onClick,
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = port.port.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = port.service,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (port.protocol == PortProtocol.UDP) {
                        PillBadge(text = stringResource(R.string.device_protocol_udp))
                    }
                }
                port.banner?.let { banner ->
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            port.latencyMs?.let { latency ->
                Text(
                    text = stringResource(R.string.device_port_latency, latency),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PortActionsDialog(
    host: String,
    port: OpenPort,
    onDismiss: () -> Unit,
    onCopy: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val url = PortSpec.browserUrl(host, port.port, port.protocol)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.device_port_actions_title, port.port, port.service))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "$host:${port.port}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                )
                port.banner?.let { banner ->
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = { onCopy("port", port.port.toString()) }) {
                    Text(stringResource(R.string.device_port_copy_port))
                }
                TextButton(onClick = { onCopy("host", host) }) {
                    Text(stringResource(R.string.device_copy_host))
                }
                if (url != null) {
                    TextButton(onClick = { onOpenUrl(url) }) {
                        Text(stringResource(R.string.device_open_in_browser))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun presetLabel(preset: PortPreset): String = stringResource(
    when (preset) {
        PortPreset.TOP_20 -> R.string.device_preset_top20
        PortPreset.TOP_100 -> R.string.device_preset_top100
        PortPreset.WEB -> R.string.device_preset_web
        PortPreset.COMMON -> R.string.device_preset_common
        PortPreset.PORT_1_1024 -> R.string.device_preset_1k
        PortPreset.FULL -> R.string.device_preset_full
        PortPreset.CUSTOM -> R.string.device_preset_custom
    },
)
