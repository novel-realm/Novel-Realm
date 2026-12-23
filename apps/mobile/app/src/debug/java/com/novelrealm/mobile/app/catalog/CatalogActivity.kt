package com.novelrealm.mobile.app.catalog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.app.root.AppNavHost
import com.novelrealm.mobile.app.root.AppRootAction
import com.novelrealm.mobile.app.root.AppRootScreen
import com.novelrealm.mobile.app.root.AppRootViewModel
import com.novelrealm.mobile.app.root.AppSystemBars
import com.novelrealm.mobile.app.root.RootNavigation
import com.novelrealm.mobile.core.data.preferences.AppTheme
import com.novelrealm.mobile.core.data.preferences.AppThemeChoice
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.systemMotion
import com.novelrealm.mobile.core.designsystem.theme.AccentPalette
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance

class CatalogActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val systemDark = isSystemInDarkTheme()
            var dark by rememberSaveable { mutableStateOf(intent.getBooleanExtra("dark", systemDark)) }
            var accent by rememberSaveable { mutableStateOf(intent.getStringExtra("accent") ?: "crimson") }
            var motion by rememberSaveable { mutableStateOf<NrMotion?>(null) }
            var compact by rememberSaveable { mutableStateOf(false) }
            var settings by rememberSaveable { mutableStateOf(false) }

            val choice = AppThemeChoice(AppTheme.named(intent.getStringExtra("theme")) ?: AppTheme.DEFAULT,
                intent.getBooleanExtra("pureBlack", false))
            val appearance = NrAppearance(dark, AccentPalette.named(accent), motion ?: systemMotion(),
                PaletteOptions.fromId(choice.theme.id, choice.pureBlack))
            NovelRealmTheme(appearance) {
                AppSystemBars(dark)
                CatalogPage(intent.getStringExtra("page"), compact, this) { settings = true }

                if (settings) {
                    this@NovelRealmTheme.CatalogSettings(
                        CatalogOptions(dark, accent, motion, compact),
                        CatalogChanges({ dark = it }, { accent = it }, { motion = it }, { compact = it }),
                        onClose = { settings = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogPage(page: String?, compact: Boolean, appearance: NrAppearance, openSettings: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(contentAlignment = Alignment.TopCenter) {
            val width = if (compact) Modifier.widthIn(max = 320.dp) else Modifier

            if (page == "shell") {
                CatalogShell(appearance, width.fillMaxWidth())
            } else {
                CatalogScreen(page, openSettings, width.fillMaxWidth(), appearance)
            }
        }
    }
}

@Composable
private fun CatalogShell(
    appearance: NrAppearance,
    modifier: Modifier = Modifier,
    root: AppRootViewModel = viewModel(factory = AppRootViewModel.Factory),
) {
    val state by root.uiState.collectAsStateWithLifecycle()

    if (state.isSignedIn) {
        AppNavHost(RootNavigation(
            onLogout = {},
            pendingTarget = state.pendingTarget,
            onOpenTarget = { root.onAction(AppRootAction.NotificationOpened(it)) },
        ), appearance, modifier)
    } else {
        AppRootScreen(modifier = modifier)
    }
}
