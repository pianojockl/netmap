package org.pianojockl.netmap.ui.tools

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.pianojockl.netmap.R
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.AndroidNetworkInfo
import org.pianojockl.netmap.domain.NetworkInterfacesFormatter
import org.pianojockl.netmap.domain.OsNetworkInterface
import org.pianojockl.netmap.ui.components.DetailScaffold
import org.pianojockl.netmap.ui.components.InfoRow
import org.pianojockl.netmap.ui.components.PillBadge
import org.pianojockl.netmap.ui.components.SectionTitle
import org.pianojockl.netmap.ui.components.copyToClipboard
import org.pianojockl.netmap.ui.components.transportLabel

@Composable
fun InterfacesScreen(
    repository: NetRepository,
    onBack: () -> Unit,
    viewModel: InterfacesViewModel = viewModel(
        factory = InterfacesViewModelFactory(repository),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snapshot = state.snapshot
    val diagnostics = remember(snapshot) { NetworkInterfacesFormatter.format(snapshot) }
    val copiedMessage = stringResource(R.string.interfaces_copied)
    val shareTitle = stringResource(R.string.interfaces_share_title)
    val copyLabel = stringResource(R.string.interfaces_copy)
    val shareLabel = stringResource(R.string.interfaces_share)

    DetailScaffold(
        title = stringResource(R.string.tools_interfaces_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = {
                copyToClipboard(context, "netmap-interfaces", diagnostics)
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
            }) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = copyLabel,
                )
            }
            IconButton(onClick = {
                runCatching {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, shareTitle)
                        putExtra(Intent.EXTRA_TEXT, diagnostics)
                    }
                    context.startActivity(Intent.createChooser(intent, shareTitle))
                }
            }) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = shareLabel,
                )
            }
            IconButton(onClick = viewModel::refresh) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionTitle(title = stringResource(R.string.interfaces_active_title))
            }
            item {
                val active = snapshot.activeNetwork
                if (active == null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.interfaces_no_active),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    AndroidNetworkCard(active)
                }
            }
            item {
                SectionTitle(
                    title = stringResource(R.string.interfaces_android_networks, snapshot.networks.size),
                )
            }
            if (snapshot.networks.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.interfaces_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(snapshot.networks, key = { it.handle ?: it.hashCode() }) { network ->
                    AndroidNetworkCard(network)
                }
            }
            item {
                SectionTitle(
                    title = stringResource(R.string.interfaces_os_interfaces, snapshot.osInterfaces.size),
                )
            }
            if (snapshot.osInterfaces.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.interfaces_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(snapshot.osInterfaces, key = { it.name }) { networkInterface ->
                    OsInterfaceCard(networkInterface)
                }
            }
        }
    }
}

@Composable
private fun AndroidNetworkCard(network: AndroidNetworkInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SettingsEthernet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = transportLabel(network.transport),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (network.isActive) {
                    PillBadge(
                        text = stringResource(R.string.interfaces_badge_active),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (network.hasVpn) {
                    PillBadge(
                        text = stringResource(R.string.interfaces_badge_vpn),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (network.hasInternet) {
                    PillBadge(
                        text = stringResource(R.string.interfaces_badge_internet),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                if (network.isValidated) {
                    PillBadge(text = stringResource(R.string.interfaces_badge_validated))
                }
            }
            InfoRow(
                icon = Icons.Filled.SettingsEthernet,
                label = stringResource(R.string.interfaces_interface),
                value = network.interfaceName ?: stringResource(R.string.interfaces_none),
            )
            network.handle?.let { handle ->
                InfoRow(
                    icon = Icons.Filled.DevicesOther,
                    label = stringResource(R.string.interfaces_handle),
                    value = handle.toString(),
                )
            }
            InfoRow(
                icon = Icons.Filled.Lan,
                label = stringResource(R.string.interfaces_ipv4),
                value = network.ipv4Addresses.joinToString(", ")
                    .ifEmpty { stringResource(R.string.interfaces_none) },
            )
            if (network.ipv6Addresses.isNotEmpty()) {
                InfoRow(
                    icon = Icons.Filled.Lan,
                    label = stringResource(R.string.interfaces_ipv6),
                    value = network.ipv6Addresses.joinToString(", "),
                )
            }
            InfoRow(
                icon = Icons.Filled.Router,
                label = stringResource(R.string.interfaces_gateway),
                value = network.gateway ?: stringResource(R.string.interfaces_none),
            )
            InfoRow(
                icon = Icons.Filled.Dns,
                label = stringResource(R.string.interfaces_dns),
                value = network.dnsServers.joinToString(", ")
                    .ifEmpty { stringResource(R.string.interfaces_none) },
            )
            if (network.routes.isNotEmpty()) {
                InfoRow(
                    icon = Icons.Filled.Router,
                    label = stringResource(R.string.interfaces_routes),
                    value = network.routes.joinToString("\n"),
                )
            }
        }
    }
}

@Composable
private fun OsInterfaceCard(networkInterface: OsNetworkInterface) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SettingsEthernet,
                    contentDescription = null,
                    tint = if (networkInterface.isUp) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = networkInterface.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    )
                    networkInterface.displayName?.let { displayName ->
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                PillBadge(
                    text = stringResource(
                        if (networkInterface.isUp) {
                            R.string.interfaces_badge_up
                        } else {
                            R.string.interfaces_badge_down
                        },
                    ),
                    containerColor = if (networkInterface.isUp) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (networkInterface.isUp) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (networkInterface.isLoopback) {
                    PillBadge(
                        text = stringResource(R.string.interfaces_badge_loopback),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (networkInterface.isVirtual) {
                    PillBadge(
                        text = stringResource(R.string.interfaces_badge_virtual),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                if (networkInterface.isPointToPoint) {
                    PillBadge(
                        text = stringResource(R.string.interfaces_badge_p2p),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (networkInterface.supportsMulticast) {
                    PillBadge(
                        text = stringResource(R.string.interfaces_badge_multicast),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            InfoRow(
                icon = Icons.Filled.Timer,
                label = stringResource(R.string.interfaces_mtu),
                value = networkInterface.mtu.toString(),
            )
            networkInterface.hardwareAddress?.let { mac ->
                InfoRow(
                    icon = Icons.Filled.DevicesOther,
                    label = stringResource(R.string.interfaces_mac),
                    value = mac,
                )
            }
            InfoRow(
                icon = Icons.Filled.Lan,
                label = stringResource(R.string.interfaces_addresses),
                value = networkInterface.addresses.joinToString("\n")
                    .ifEmpty { stringResource(R.string.interfaces_none) },
            )
        }
    }
}
