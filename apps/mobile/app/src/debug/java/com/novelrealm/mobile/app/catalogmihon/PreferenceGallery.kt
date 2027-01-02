// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.app.catalogmihon

import com.novelrealm.mobile.core.designsystem.preference.TogglePreference
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.preference.ListPreference
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.preference.CheckboxPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.InfoWidget
import com.novelrealm.mobile.core.designsystem.preference.ListPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.PreferenceGroupHeader
import com.novelrealm.mobile.core.designsystem.preference.SwitchPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preferencedialog.EditTextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preferencedialog.MultiSelectListPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preferencedialog.TextPreference
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.settingsitem.SliderItem

private val GalleryColumnRange = 1..6

internal val PreferenceGallery = CatalogFamily("Préférences", "mihon-preferences", page = { PreferenceGalleryPage(it) })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreferenceGalleryPage(close: () -> Unit) {
    var show by rememberSaveable { mutableStateOf(true) }
    var badges by rememberSaveable { mutableStateOf(false) }
    var columns by rememberSaveable { mutableIntStateOf(2) }
    var shelf by rememberSaveable { mutableStateOf("À suivre") }
    var kinds by rememberSaveable { mutableStateOf(listOf("chapters")) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(onBack = close)
    Scaffold(bars = ScaffoldBars(topBar = { AppBar("Paramètres", options = AppBarOptions(navigateUp = close,
        scrollBehavior = it)) })) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            PreferenceGroupHeader("Bibliothèque")
            ListPreferenceWidget(ListPreference("Mode d’affichage", mapOf(0 to "Grille compacte",
                1 to "Grille confortable"), PreferenceOptions(icon = Icons.Rounded.ColorLens)), view, { view = it })
            SliderItem(columns, GalleryColumnRange, "Colonnes en mode portrait") { columns = it }
            EditTextPreferenceWidget(TextPreference("Nom de l’étagère", shelf), { shelf = it })
            PreferenceGroupHeader("Notifications")
            SwitchPreferenceWidget(TogglePreference("Nouveaux chapitres", show, PreferenceOptions(subtitle =
                "Romans de votre bibliothèque", icon = Icons.Rounded.Notifications)), { show = it })
            CheckboxPreferenceWidget("Afficher les compteurs", badges, { badges = it })

            val types = mapOf("chapters" to "Nouveaux chapitres", "reviews" to "Avis")
            MultiSelectListPreferenceWidget(ListPreference("Types de publication", types), kinds.toSet(),
                { kinds = it.toList() })

            InfoWidget("Vous pouvez modifier les notifications de lecture à tout moment.")
        }
    }
}
