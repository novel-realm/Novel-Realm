package com.novelrealm.mobile.app.catalogthemes

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsAction
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsUiState
import com.novelrealm.mobile.feature.reader.style.ReaderPreview
import com.novelrealm.mobile.feature.reader.style.ReaderSettingsSheet

internal val ReaderAppearanceGallery =
    CatalogFamily("Papier du lecteur", "mihon-reader-theme", page = { this.ReaderPaper(it) })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NrAppearance.ReaderPaper(onBack: () -> Unit) {
    val appearance = this

    var preferences by remember { mutableStateOf(ReaderSettings(theme = ReaderTheme.SEPIA)) }
    var open by rememberSaveable { mutableStateOf(false) }
    Scaffold(bars = ScaffoldBars(topBar = { scroll ->
        AppBar("Papier du lecteur", options = AppBarOptions(navigateUp = onBack, scrollBehavior = scroll, actions = {
            NrIconButton(NrIconButtonSpec("Réglages de lecture", Icons.Outlined.Tune), { open = true }, owner =
                appearance)
        }))
    })) { padding ->
        ReaderPreview(preferences, Modifier.padding(padding))
    }

    if (open) appearance.ReaderSettingsSheet(ReaderSettingsUiState(preferences), { action ->
        if (action is ReaderSettingsAction.Update) preferences = action.transform(preferences)

        if (action == ReaderSettingsAction.Reset) preferences = ReaderSettings.DEFAULT
    }, { open = false })
}
