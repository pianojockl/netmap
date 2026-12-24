package org.pianojockl.netmap.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.pianojockl.netmap.BuildConfig
import org.pianojockl.netmap.R
import org.pianojockl.netmap.data.settings.AppSettings
import org.pianojockl.netmap.data.settings.AppSettingsState
import org.pianojockl.netmap.data.settings.ThemeMode
import org.pianojockl.netmap.domain.PortPreset
import org.pianojockl.netmap.ui.components.MainTab
import org.pianojockl.netmap.ui.components.MainTabScaffold
import org.pianojockl.netmap.ui.components.SectionTitle

@Composable
fun SettingsScreen(
    settings: AppSettings,
    state: AppSettingsState,
    onNavigateTab: (MainTab) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val presets = remember { listOf(PortPreset.TOP_20, PortPreset.TOP_100, PortPreset.WEB, PortPreset.COMMON) }

    MainTabScaffold(
        selectedTab = MainTab.SETTINGS,
        title = stringResource(R.string.settings_title),
        onTabSelected = onNavigateTab,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SettingsSection(title = stringResource(R.string.settings_appearance)) {
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ChoiceRow(
                        label = stringResource(R.string.settings_theme_system),
                        selected = state.themeMode == ThemeMode.SYSTEM,
                        onClick = { settings.setThemeMode(ThemeMode.SYSTEM) },
                    )
                    ChoiceRow(
                        label = stringResource(R.string.settings_theme_light),
                        selected = state.themeMode == ThemeMode.LIGHT,
                        onClick = { settings.setThemeMode(ThemeMode.LIGHT) },
                    )
                    ChoiceRow(
                        label = stringResource(R.string.settings_theme_dark),
                        selected = state.themeMode == ThemeMode.DARK,
                        onClick = { settings.setThemeMode(ThemeMode.DARK) },
                    )
                }
            }
            item {
                SettingsSection(title = stringResource(R.string.settings_scan)) {
                    Text(
                        text = stringResource(R.string.settings_default_ports),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    presets.forEach { preset ->
                        ChoiceRow(
                            label = presetLabel(preset),
                            selected = state.defaultPortPreset == preset,
                            onClick = { settings.setDefaultPortPreset(preset) },
                        )
                    }
                }
            }
            item {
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
                            text = stringResource(R.string.settings_about),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.settings_about_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.settings_attribution),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { uriHandler.openUri("https://standards-oui.ieee.org/") }) {
                            Text(stringResource(R.string.settings_attribution_link))
                        }
                        Text(
                            text = stringResource(R.string.settings_legal),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title = title)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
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
