package com.arrhub.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import com.arrhub.app.data.settings.ThemeMode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.di.LocalAppContainer
import com.arrhub.app.ui.navigation.AppShell
import com.arrhub.app.ui.navigation.Section
import com.arrhub.app.ui.theme.ArrHubTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** Link magnet recebido de outra app (browser, etc.). */
    private val incomingLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        val container = (application as ArrHubApp).container

        // Mantém o splash do sistema até as definições (cifradas) estarem carregadas.
        val content: View = findViewById(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val ready = container.settings.settings.value != null
                if (ready) content.viewTreeObserver.removeOnPreDrawListener(this)
                return ready
            }
        })

        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                val settings by container.settings.settings.collectAsStateWithLifecycle()
                val dark = when (settings?.themeMode ?: ThemeMode.SYSTEM) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                // Ícones da barra de estado/navegação claros no modo escuro e escuros no modo claro.
                LaunchedEffect(dark) {
                    val transparent = android.graphics.Color.TRANSPARENT
                    val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
                ArrHubTheme(darkTheme = dark) {
                    val link by incomingLink.collectAsStateWithLifecycle()
                    settings?.let { loaded ->
                        val start = remember { Section.startFor(loaded) }
                        val sideNavExpanded = remember { loaded.sideNavExpanded }
                        AppShell(
                            startSection = start,
                            initialSideNavExpanded = sideNavExpanded,
                            incomingLink = link,
                            onLinkConsumed = { incomingLink.value = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.dataString ?: return
        if (data.startsWith("magnet:", ignoreCase = true)) incomingLink.value = data
    }
}
