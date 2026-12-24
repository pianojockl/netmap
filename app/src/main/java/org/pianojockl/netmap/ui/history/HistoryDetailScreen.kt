package org.pianojockl.netmap.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.pianojockl.netmap.R
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.ui.components.DetailScaffold
import org.pianojockl.netmap.ui.components.DeviceCard
import org.pianojockl.netmap.ui.components.InfoRow
import org.pianojockl.netmap.ui.components.SectionTitle
import org.pianojockl.netmap.ui.components.durationSeconds
import org.pianojockl.netmap.ui.components.formatDateTime

@Composable
fun HistoryDetailScreen(
    repository: NetRepository,
    sessionId: Long,
    onBack: () -> Unit,
    onDeviceClick: (String) -> Unit,
    viewModel: HistoryDetailViewModel = viewModel(
        factory = HistoryDetailViewModelFactory(repository, sessionId),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    DetailScaffold(
        title = stringResource(R.string.history_detail_title),
        onBack = onBack,
    ) { padding ->
        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.session?.let { session ->
                    item {
                        val duration = remember(session.startedAt, session.finishedAt) {
                            durationSeconds(session.startedAt, session.finishedAt)
                        }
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
                                    text = session.network,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                InfoRow(
                                    icon = Icons.Filled.Wifi,
                                    label = stringResource(R.string.history_session_network),
                                    value = session.network,
                                )
                                InfoRow(
                                    icon = Icons.Filled.Timer,
                                    label = stringResource(R.string.history_session_duration),
                                    value = stringResource(R.string.history_duration_seconds, duration),
                                )
                                InfoRow(
                                    icon = Icons.Filled.Timer,
                                    label = stringResource(R.string.history_started),
                                    value = formatDateTime(session.startedAt),
                                )
                            }
                        }
                    }
                }
                item {
                    SectionTitle(
                        title = stringResource(R.string.history_devices_title, state.devices.size),
                    )
                }
                if (state.devices.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.history_no_devices),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
}
