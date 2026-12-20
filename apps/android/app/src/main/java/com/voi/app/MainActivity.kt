package com.voi.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.i18n.VoiStrings
import com.voi.app.core.theme.AppThemeMode
import com.voi.app.core.theme.VoiTheme
import com.voi.app.ui.AppViewModel
import com.voi.app.ui.navigation.VoiRoot

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appViewModel.handleDeepLink(intent?.dataString)

        setContent {
            val state by appViewModel.uiState.collectAsState()
            val strings = remember(state.prefs.language) { VoiStrings(state.prefs.language) }
            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.prefs.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            CompositionLocalProvider(LocalVoiStrings provides strings) {
                VoiTheme(themeMode = state.prefs.themeMode) {
                    VoiRoot(appViewModel = appViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        appViewModel.handleDeepLink(intent.dataString)
    }

    override fun onResume() {
        super.onResume()
        appViewModel.onForegroundResumed()
    }
}
