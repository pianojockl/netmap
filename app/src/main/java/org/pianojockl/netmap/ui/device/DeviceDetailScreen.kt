package org.pianojockl.netmap.ui.device

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.PortListError
import org.pianojockl.netmap.domain.PortPreset
import org.pianojockl.netmap.ui.components.DetailScaffold
import org.pianojockl.netmap.ui.components.ErrorCard
import org.pianojockl.netmap.ui.components.InfoRow
import org.pianojockl.netmap.ui.components.PillBadge
import org.pianojockl.netmap.ui.components.SectionTitle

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
            item {
                DeviceHeaderCard(state)
            }
            item {
                FilledTonalButton(
                    onClick = { onTraceroute(ip) },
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
                    onPresetChange = viewModel::onPresetChange,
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
                        title = stringResource(R.string.device_port_open_title, state.openPorts.size),
                    )
                }
                if (state.openPorts.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.device_port_none),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(state.openPorts, key = { it.port }) { port ->
                        PortRow(port)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceHeaderCard(state: DeviceDetailUiState) {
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
                        text = device.hostname ?: device.vendor ?: stringResource(R.string.device_unknown),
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
                value = device.vendor ?: stringResource(R.string.scan_unknown_vendor),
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortScanCard(
    state: DeviceDetailUiState,
    onPresetChange: (PortPreset) -> Unit,
    onCustomPortsChange: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val portErrorText = state.portError?.let { error ->
        stringResource(
            when (error) {
                PortListError.EMPTY, PortListError.INVALID -> R.string.device_port_invalid
                PortListError.TOO_MANY -> R.string.device_port_too_many
            },
        )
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
                items(PortPreset.entries.toList(), key = { it.name }) { preset ->
                    FilterChip(
                        selected = state.preset == preset,
                        onClick = { onPresetChange(preset) },
                        enabled = !state.portScanning,
                        label = { Text(presetLabel(preset)) },
                    )
                }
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
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.device_port_start))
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
private fun PortRow(port: OpenPort) {
    Card(
        modifier = Modifier.fillMaxWidth(),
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
                Text(
                    text = port.service,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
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
private fun presetLabel(preset: PortPreset): String = stringResource(
    when (preset) {
        PortPreset.TOP_20 -> R.string.device_preset_top20
        PortPreset.TOP_100 -> R.string.device_preset_top100
        PortPreset.WEB -> R.string.device_preset_web
        PortPreset.COMMON -> R.string.device_preset_common
        PortPreset.CUSTOM -> R.string.device_preset_custom
    },
)
