package org.pianojockl.netmap.ui.scan

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.pianojockl.netmap.R
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.NetworkSnapshot
import org.pianojockl.netmap.domain.TargetError
import org.pianojockl.netmap.ui.components.DeviceCard
import org.pianojockl.netmap.ui.components.EmptyState
import org.pianojockl.netmap.ui.components.ErrorCard
import org.pianojockl.netmap.ui.components.InfoRow
import org.pianojockl.netmap.ui.components.LocalNetworkPermissionCard
import org.pianojockl.netmap.ui.components.MainTab
import org.pianojockl.netmap.ui.components.MainTabScaffold
import org.pianojockl.netmap.ui.components.PillBadge
import org.pianojockl.netmap.ui.components.SectionTitle
import org.pianojockl.netmap.ui.components.rememberLocalNetworkPermissionState
import org.pianojockl.netmap.ui.components.transportLabel

@Composable
fun ScanScreen(
    repository: NetRepository,
    onDeviceClick: (String) -> Unit,
    onNavigateTab: (MainTab) -> Unit,
    viewModel: ScanViewModel = viewModel(factory = ScanViewModelFactory(repository)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val permissionState = rememberLocalNetworkPermissionState()

    MainTabScaffold(
        selectedTab = MainTab.SCAN,
        title = stringResource(R.string.scan_title),
        onTabSelected = onNavigateTab,
        actions = {
            IconButton(onClick = { viewModel.refreshNetwork() }) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.action_refresh),
                )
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
                Text(
                    text = stringResource(R.string.scan_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!permissionState.granted) {
                item {
                    LocalNetworkPermissionCard(state = permissionState)
                }
            }
            item {
                NetworkCard(
                    snapshot = state.network,
                    availableNetworks = state.availableNetworks,
                    onSelectNetwork = viewModel::selectNetwork,
                    onUseCurrent = { viewModel.setTargetToCurrentNetwork() },
                )
            }
            item {
                ScanControlCard(
                    state = state,
                    enabled = permissionState.granted,
                    onTargetChange = viewModel::onTargetChange,
                    onStart = {
                        focusManager.clearFocus()
                        viewModel.startScan()
                    },
                    onStop = viewModel::cancelScan,
                )
            }
            state.bindingError?.let { interfaceName ->
                item {
                    ErrorCard(
                        message = stringResource(R.string.scan_interface_bind_error, interfaceName),
                    )
                }
            }
            state.error?.let { message ->
                item {
                    ErrorCard(message = stringResource(R.string.scan_error, message))
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(
                        title = stringResource(R.string.scan_devices_title, state.devices.size),
                        modifier = Modifier.weight(1f),
                    )
                    if (state.completed && state.savedToHistory) {
                        Text(
                            text = stringResource(R.string.scan_saved),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
            if (state.devices.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Wifi,
                        title = stringResource(R.string.scan_empty_title),
                        hint = if (state.completed) {
                            stringResource(R.string.scan_no_devices)
                        } else {
                            stringResource(R.string.scan_empty_hint)
                        },
                    )
                }
            } else {
                items(state.devices, key = { it.ip }) { device ->
                    DeviceCard(
                        device = device,
                        onClick = { onDeviceClick(device.ip) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetworkCard(
    snapshot: NetworkSnapshot,
    availableNetworks: List<NetworkSnapshot>,
    onSelectNetwork: (Long?) -> Unit,
    onUseCurrent: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.network_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                PillBadge(text = transportLabel(snapshot.transport))
            }
            if (availableNetworks.size > 1) {
                Text(
                    text = stringResource(R.string.scan_interface_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        availableNetworks,
                        key = { it.networkHandle ?: it.interfaceName?.hashCode() ?: 0 },
                    ) { network ->
                        val label = buildString {
                            append(transportLabel(network.transport))
                            network.interfaceName?.let { append(" · ").append(it) }
                            network.cidr?.let { append(" · ").append(it) }
                        }
                        FilterChip(
                            selected = snapshot.networkHandle == network.networkHandle &&
                                snapshot.interfaceName == network.interfaceName,
                            onClick = { onSelectNetwork(network.networkHandle) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            InfoRow(
                icon = Icons.Filled.Lan,
                label = stringResource(R.string.network_local_ip),
                value = snapshot.localIp ?: stringResource(R.string.network_unknown),
            )
            InfoRow(
                icon = Icons.Filled.Router,
                label = stringResource(R.string.network_subnet),
                value = snapshot.cidr ?: stringResource(R.string.network_unknown),
            )
            snapshot.gateway?.let { gateway ->
                InfoRow(
                    icon = Icons.Filled.SettingsEthernet,
                    label = stringResource(R.string.network_gateway),
                    value = gateway,
                )
            }
            if (snapshot.dnsServers.isNotEmpty()) {
                InfoRow(
                    icon = Icons.Filled.Dns,
                    label = stringResource(R.string.network_dns),
                    value = snapshot.dnsServers.joinToString(", "),
                )
            }
            if (snapshot.cidr != null) {
                TextButton(onClick = onUseCurrent) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.scan_use_current))
                }
            }
        }
    }
}

@Composable
private fun ScanControlCard(
    state: ScanUiState,
    enabled: Boolean,
    onTargetChange: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val targetErrorText = state.targetError?.let { error ->
        stringResource(
            when (error) {
                TargetError.EMPTY -> R.string.scan_target_empty
                TargetError.INVALID -> R.string.scan_target_invalid
                TargetError.TOO_LARGE -> R.string.scan_target_too_large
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
            OutlinedTextField(
                value = state.target,
                onValueChange = onTargetChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.scanning,
                singleLine = true,
                isError = targetErrorText != null,
                label = { Text(stringResource(R.string.scan_target_label)) },
                placeholder = { Text(stringResource(R.string.scan_target_hint)) },
                supportingText = {
                    Text(
                        text = targetErrorText ?: stringResource(R.string.scan_target_max),
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                keyboardActions = KeyboardActions(onDone = { onStart() }),
                leadingIcon = {
                    Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                },
            )
            if (state.scanning) {
                LinearProgressIndicator(
                    progress = { state.progress.fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(
                        R.string.scan_progress,
                        state.progress.scanned,
                        state.progress.total,
                        state.progress.found,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.scan_scanning_hint),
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
                    Text(stringResource(R.string.scan_stop))
                }
            } else {
                Button(
                    onClick = onStart,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.scan_start))
                }
            }
        }
    }
}
