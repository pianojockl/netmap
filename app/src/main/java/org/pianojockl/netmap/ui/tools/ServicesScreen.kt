package org.pianojockl.netmap.ui.tools

import android.widget.Toast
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.pianojockl.netmap.R
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.DiscoveredService
import org.pianojockl.netmap.ui.components.DetailScaffold
import org.pianojockl.netmap.ui.components.EmptyState
import org.pianojockl.netmap.ui.components.ErrorCard
import org.pianojockl.netmap.ui.components.PillBadge
import org.pianojockl.netmap.ui.components.SectionTitle
import org.pianojockl.netmap.ui.components.copyToClipboard

@Composable
fun ServicesScreen(
    repository: NetRepository,
    onBack: () -> Unit,
    viewModel: ServicesViewModel = viewModel(factory = ServicesViewModelFactory(repository)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    DetailScaffold(
        title = stringResource(R.string.services_title),
        onBack = onBack,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.services_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.discovering) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = stringResource(R.string.services_running),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                onClick = viewModel::stop,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.services_stop))
                            }
                        } else {
                            Button(
                                onClick = viewModel::start,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.services_start))
                            }
                        }
                    }
                }
            }
            state.error?.let { message ->
                item {
                    ErrorCard(message = stringResource(R.string.services_error, message))
                }
            }
            if (state.services.isNotEmpty()) {
                item {
                    SectionTitle(
                        title = stringResource(R.string.services_count, state.services.size),
                    )
                }
                items(
                    items = state.services,
                    key = { "${it.type}|${it.name}|${it.host}|${it.port}" },
                ) { service ->
                    ServiceCard(service)
                }
            } else if (!state.discovering) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Sensors,
                        title = stringResource(R.string.services_empty_title),
                        hint = if (state.startedOnce) {
                            stringResource(R.string.services_none)
                        } else {
                            stringResource(R.string.services_empty_hint)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ServiceCard(service: DiscoveredService) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val copiedMessage = stringResource(R.string.copied)
    val normalizedType = service.type.trimEnd('.')
    val host = service.host ?: service.addresses.firstOrNull()
    val port = service.port
    val url = when (normalizedType) {
        "_http._tcp" -> host?.let { h -> if (port != null) "http://$h:$port" else "http://$h" }
        "_https._tcp" -> host?.let { h -> if (port != null) "https://$h:$port" else "https://$h" }
        else -> null
    }
    val copyAction: (String, String) -> Unit = { label, text ->
        copyToClipboard(context, label, text)
        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = service.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PillBadge(text = service.type.trimEnd('.'))
            }
            service.host?.let { serviceHost ->
                Text(
                    text = stringResource(R.string.services_host, serviceHost),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
            service.port?.let { servicePort ->
                Text(
                    text = stringResource(R.string.services_port, servicePort),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (service.addresses.isNotEmpty()) {
                Text(
                    text = service.addresses.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
            if (normalizedType == "_ssh._tcp") {
                Text(
                    text = stringResource(R.string.services_ssh_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (host != null || service.addresses.isNotEmpty() || url != null) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (host != null) {
                        item {
                            TextButton(onClick = { copyAction("host", host) }) {
                                Text(stringResource(R.string.services_copy_host))
                            }
                        }
                    }
                    if (service.addresses.isNotEmpty()) {
                        item {
                            TextButton(onClick = {
                                copyAction("address", service.addresses.joinToString(", "))
                            }) {
                                Text(stringResource(R.string.services_copy_address))
                            }
                        }
                    }
                    if (url != null) {
                        item {
                            TextButton(onClick = { runCatching { uriHandler.openUri(url) } }) {
                                Text(stringResource(R.string.services_open_browser))
                            }
                        }
                    }
                }
            }
        }
    }
}
