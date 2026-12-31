package com.playvo.player

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.ai.configureAppCheck
import com.playvo.player.domain.model.AppThemeMode
import com.playvo.player.ui.MediaXAppViewModel
import com.playvo.player.ui.navigation.MediaXAppShell
import com.playvo.player.ui.theme.MediaXTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    companion object {
        const val EXTRA_OPEN_ACTIVE_PLAYER = "com.playvo.player.extra.OPEN_ACTIVE_PLAYER"
    }

    private val appViewModel: MediaXAppViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        if (savedInstanceState == null) {
            dispatchIncomingIntent(intent)
        }
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val themeConfig by appViewModel.themeConfig.collectAsStateWithLifecycle()
            val isDarkTheme = when (themeConfig.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(isDarkTheme) {
                val style = if (isDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            MediaXTheme(themeConfig = themeConfig) {
                MediaXAppShell(
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    appViewModel = appViewModel
                )
            }
        }
        configureAppCheck(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIncomingIntent(intent)
    }

    private fun dispatchIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        if (incoming.action == Intent.ACTION_VIEW) {
            appViewModel.handleExternalViewIntent(incoming)
        } else if (incoming.getBooleanExtra(EXTRA_OPEN_ACTIVE_PLAYER, false)) {
            appViewModel.requestOpenActivePlayer()
        }
    }
}
