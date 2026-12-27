// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.app.catalogmihon

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.tabs.TabContent
import com.novelrealm.mobile.core.designsystem.tabs.TabbedScreen
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

internal val StatesGallery = CatalogFamily("Onglets et états", "mihon-states", page = { StatesGalleryPage(it, owner =
    this@CatalogFamily) })

@Composable
internal fun StatesGalleryPage(close: () -> Unit, feed: Boolean = false, owner: NrAppearance = materialAppearance()) {
    BackHandler(onBack = close)

    if (feed) return EmptyScreen("Aucune publication")

    TabbedScreen("Explorer", listOf(
        TabContent("Romans", 0, searchEnabled = true) { padding, _ ->
            EmptyScreen("Aucun roman", Modifier.padding(padding))
        },
        TabContent("Lecteurs") { padding, _ -> LoadingScreen(Modifier.padding(padding),
            owner = owner) },
    ))
}
