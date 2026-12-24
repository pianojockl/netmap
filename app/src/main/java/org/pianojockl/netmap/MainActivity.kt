package org.pianojockl.netmap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pianojockl.netmap.data.settings.ThemeMode
import org.pianojockl.netmap.ui.theme.NetMapTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as NetMapApplication
        setContent {
            val settingsState by app.settings.state.collectAsStateWithLifecycle()
            val darkTheme = when (settingsState.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            NetMapTheme(darkTheme = darkTheme) {
                NetMapApp(
                    repository = app.repository,
                    settings = app.settings,
                )
            }
        }
    }
}
