package org.pianojockl.netmap.ui.tools

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.pianojockl.netmap.R
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.domain.IpUtils
import org.pianojockl.netmap.domain.TracerouteFormatter
import org.pianojockl.netmap.domain.TracerouteHop
import org.pianojockl.netmap.ui.components.DetailScaffold
import org.pianojockl.netmap.ui.components.EmptyState
import org.pianojockl.netmap.ui.components.ErrorCard
import org.pianojockl.netmap.ui.components.SectionTitle
import org.pianojockl.netmap.ui.components.copyToClipboard

private val MAX_HOPS_OPTIONS = listOf(15, 30, 64)
private val TIMEOUT_OPTIONS = listOf(1, 2, 3)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracerouteScreen(
    repository: NetRepository,
    initialTarget: String,
    onBack: () -> Unit,
    viewModel: TracerouteViewModel = viewModel(
        factory = TracerouteViewModelFactory(repository, initialTarget),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.traceroute_result_copied)
    val shareTitle = stringResource(R.string.traceroute_share_title)
    val resultText = remember(state.target, state.hops) {
        TracerouteFormatter.format(state.target.trim(), state.hops)
    }
    val networkSnapshot = remember { repository.networkSnapshot() }
    val externalVpnHint = networkSnapshot.vpnActive &&
        state.resolvedIp?.let { !IpUtils.isPrivateIpv4(it) } == true

    DetailScaffold(
        title = stringResource(R.string.traceroute_title),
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
                        OutlinedTextField(
                            value = state.target,
                            onValueChange = viewModel::onTargetChange,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.running,
                            singleLine = true,
                            isError = state.targetError,
                            label = { Text(stringResource(R.string.traceroute_target_label)) },
                            placeholder = { Text(stringResource(R.string.traceroute_target_hint)) },
                            supportingText = if (state.targetError) {
                                { Text(stringResource(R.string.traceroute_target_empty)) }
                            } else {
                                null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            keyboardActions = KeyboardActions(onDone = { viewModel.start() }),
                        )
                        state.resolvedIp?.let { ip ->
                            Text(
                                text = stringResource(R.string.traceroute_resolved, ip),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = stringResource(R.string.traceroute_max_hops),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MAX_HOPS_OPTIONS) { hops ->
                                FilterChip(
                                    selected = state.maxHops == hops,
                                    onClick = { viewModel.onMaxHopsChange(hops) },
                                    enabled = !state.running,
                                    label = { Text(hops.toString()) },
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.traceroute_timeout_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TIMEOUT_OPTIONS) { seconds ->
                                FilterChip(
                                    selected = state.timeoutSeconds == seconds,
                                    onClick = { viewModel.onTimeoutChange(seconds) },
                                    enabled = !state.running,
                                    label = { Text(stringResource(R.string.traceroute_timeout_value, seconds)) },
                                )
                            }
                        }
                        FilterChip(
                            selected = state.accurate,
                            onClick = { viewModel.onAccurateChange(!state.accurate) },
                            enabled = !state.running,
                            label = { Text(stringResource(R.string.traceroute_accurate)) },
                        )
                        if (state.running) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = stringResource(R.string.traceroute_running, state.target.trim()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                                Text(stringResource(R.string.traceroute_stop))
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
                                Text(stringResource(R.string.traceroute_start))
                            }
                        }
                    }
                }
            }
            if (state.unknownHost) {
                item {
                    ErrorCard(message = stringResource(R.string.traceroute_unknown_host))
                }
            }
            state.error?.let { message ->
                item {
                    ErrorCard(message = stringResource(R.string.traceroute_error, message))
                }
            }
            if (externalVpnHint) {
                item {
                    ErrorCard(message = stringResource(R.string.traceroute_vpn_external_hint))
                }
            }
            if (state.hops.isNotEmpty()) {
                item {
                    SectionTitle(
                        title = stringResource(R.string.traceroute_hops_title, state.hops.size),
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(context, "traceroute", resultText)
                                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(stringResource(R.string.traceroute_copy_result))
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, shareTitle)
                                        putExtra(Intent.EXTRA_TEXT, resultText)
                                    }
                                    context.startActivity(Intent.createChooser(intent, shareTitle))
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(stringResource(R.string.traceroute_share_result))
                        }
                    }
                }
                items(state.hops, key = { it.ttl }) { hop ->
                    HopRow(hop)
                }
            } else if (!state.running) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Route,
                        title = stringResource(R.string.traceroute_empty_title),
                        hint = stringResource(R.string.traceroute_empty_hint),
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.traceroute_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun HopRow(hop: TracerouteHop) {
    val minLatency = hop.minLatencyMs
    val avgLatency = hop.avgLatencyMs
    val latencyLabel = when {
        minLatency == null -> null
        hop.latenciesMs.size > 1 && avgLatency != null ->
            stringResource(R.string.traceroute_latency_multi, minLatency, avgLatency)
        else -> stringResource(R.string.scan_latency, minLatency)
    }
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
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            hop.timedOut -> MaterialTheme.colorScheme.surfaceVariant
                            hop.isDestination -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = hop.ttl.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        hop.timedOut -> MaterialTheme.colorScheme.onSurfaceVariant
                        hop.isDestination -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    },
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hop.ip ?: stringResource(R.string.traceroute_timeout),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                hop.hostname?.let { hostname ->
                    Text(
                        text = hostname,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hop.isDestination) {
                    Text(
                        text = stringResource(R.string.traceroute_reached),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            latencyLabel?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
