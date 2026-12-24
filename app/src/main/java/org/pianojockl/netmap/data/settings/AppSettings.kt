package org.pianojockl.netmap.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.pianojockl.netmap.domain.PortPreset

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class AppSettingsState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultPortPreset: PortPreset = PortPreset.TOP_20,
)

class AppSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("netmap_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettingsState> = _state.asStateFlow()

    private fun load(): AppSettingsState {
        val themeName = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        val presetName = prefs.getString(KEY_PORT_PRESET, PortPreset.TOP_20.name) ?: PortPreset.TOP_20.name
        val theme = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SYSTEM)
        val preset = runCatching { PortPreset.valueOf(presetName) }.getOrDefault(PortPreset.TOP_20)
        return AppSettingsState(themeMode = theme, defaultPortPreset = preset)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _state.value = _state.value.copy(themeMode = mode)
    }

    fun setDefaultPortPreset(preset: PortPreset) {
        prefs.edit().putString(KEY_PORT_PRESET, preset.name).apply()
        _state.value = _state.value.copy(defaultPortPreset = preset)
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_PORT_PRESET = "default_port_preset"
    }
}
