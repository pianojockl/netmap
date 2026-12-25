package org.pianojockl.netmap.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.pianojockl.netmap.R
import org.pianojockl.netmap.ui.components.LocalNetworkPermissionCard
import org.pianojockl.netmap.ui.components.MainTab
import org.pianojockl.netmap.ui.components.MainTabScaffold
import org.pianojockl.netmap.ui.components.rememberLocalNetworkPermissionState

@Composable
fun ToolsScreen(
    onTracerouteClick: () -> Unit,
    onServicesClick: () -> Unit,
    onInterfacesClick: () -> Unit,
    onNavigateTab: (MainTab) -> Unit,
) {
    val permissionState = rememberLocalNetworkPermissionState()
    MainTabScaffold(
        selectedTab = MainTab.TOOLS,
        title = stringResource(R.string.tools_title),
        onTabSelected = onNavigateTab,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!permissionState.granted) {
                item {
                    LocalNetworkPermissionCard(state = permissionState)
                }
            }
            item {
                ToolCard(
                    icon = Icons.Filled.Route,
                    title = stringResource(R.string.tools_traceroute_title),
                    description = stringResource(R.string.tools_traceroute_desc),
                    enabled = permissionState.granted,
                    onClick = onTracerouteClick,
                )
            }
            item {
                ToolCard(
                    icon = Icons.Filled.Sensors,
                    title = stringResource(R.string.tools_services_title),
                    description = stringResource(R.string.tools_services_desc),
                    enabled = permissionState.granted,
                    onClick = onServicesClick,
                )
            }
            item {
                ToolCard(
                    icon = Icons.Filled.SettingsEthernet,
                    title = stringResource(R.string.tools_interfaces_title),
                    description = stringResource(R.string.tools_interfaces_desc),
                    enabled = true,
                    onClick = onInterfacesClick,
                )
            }
            item {
                Text(
                    text = stringResource(R.string.settings_legal),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ToolCard(
    icon: ImageVector,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                enabled = enabled,
                onClickLabel = stringResource(R.string.action_open),
                onClick = onClick,
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
