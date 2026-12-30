package com.novelrealm.mobile.app.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.novelrealm.mobile.app.catalogbooks.CatalogBookDetail
import com.novelrealm.mobile.app.catalogbooks.CatalogBooks
import com.novelrealm.mobile.app.catalogbooks.HeadingFamily
import com.novelrealm.mobile.app.catalogbooks.NovelFamily
import com.novelrealm.mobile.app.catalogbooks.catalogCard
import com.novelrealm.mobile.app.catalogcontrols.DetailFamily
import com.novelrealm.mobile.app.catalogcontrols.GestureFamily
import com.novelrealm.mobile.app.catalogcontrols.MemberFamily
import com.novelrealm.mobile.app.catalogcontrols.MenuFamily
import com.novelrealm.mobile.app.catalogcontrols.OverlayControlsFamily
import com.novelrealm.mobile.app.catalogcontrols.PickerFamily
import com.novelrealm.mobile.app.catalogeditor.EditorFamily
import com.novelrealm.mobile.app.catalogexamples.ActionFamily
import com.novelrealm.mobile.app.catalogexamples.ChoiceFamily
import com.novelrealm.mobile.app.catalogexamples.NavigationFamily
import com.novelrealm.mobile.app.catalogexamples.SurfaceFamily
import com.novelrealm.mobile.app.catalogexamples.TypeFamily
import com.novelrealm.mobile.app.catalogmihon.ChapterGallery
import com.novelrealm.mobile.app.catalogmihon.DenseGallery
import com.novelrealm.mobile.app.catalogmihon.FilterGallery
import com.novelrealm.mobile.app.catalogmihon.LibraryGallery
import com.novelrealm.mobile.app.catalogmihon.PreferenceGallery
import com.novelrealm.mobile.app.catalogmihon.SelectionGallery
import com.novelrealm.mobile.app.catalogmihon.StatesGallery
import com.novelrealm.mobile.app.catalogscenes.FeedbackFamily
import com.novelrealm.mobile.app.catalogscenes.FieldFamily
import com.novelrealm.mobile.app.catalogscenes.HistoryScene
import com.novelrealm.mobile.app.catalogscenes.ListFamily
import com.novelrealm.mobile.app.catalogscenes.OverlayFamily
import com.novelrealm.mobile.app.catalogscenes.books
import com.novelrealm.mobile.app.catalogthemes.ReaderAppearanceGallery
import com.novelrealm.mobile.app.catalogthemes.ThemeGallery
import com.novelrealm.mobile.app.catalogtokens.ColorFamily
import com.novelrealm.mobile.app.catalogtokens.GeometryFamily
import com.novelrealm.mobile.app.catalogtokens.HapticFamily
import com.novelrealm.mobile.app.catalogtokens.MotionFamily
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

internal val families = listOf(
    ThemeGallery, ReaderAppearanceGallery, LibraryGallery, DenseGallery, FilterGallery, SelectionGallery,
    ChapterGallery, PreferenceGallery, StatesGallery, ActionFamily, ColorFamily, TypeFamily, SurfaceFamily,
    GeometryFamily, MotionFamily, HapticFamily, NavigationFamily, FieldFamily, ChoiceFamily, PickerFamily,
    MenuFamily, OverlayControlsFamily, GestureFamily, ListFamily, NovelFamily, HeadingFamily,
    MemberFamily, DetailFamily,
    FeedbackFamily, OverlayFamily, EditorFamily,
)

@Composable
internal fun CatalogScreen(initial: String?, openSettings: () -> Unit, modifier: Modifier = Modifier,
    appearance: NrAppearance = materialAppearance()) {
    var page by rememberSaveable { mutableStateOf(initial ?: "overview") }
    val overview = page == "overview"
    val family = families.find { it.title == page || it.route == page }
    val back = { page = if (family == null) "overview" else "families" }
    val actions: @Composable () -> Unit = {
        NrIconButton(NrIconButtonSpec("Réglages du catalogue", Icons.Outlined.Tune), openSettings, owner = appearance)
    }

    BackHandler(!overview, onBack = back)

    books.firstOrNull { page == "roman/${it.title}" }?.let {
        appearance.CatalogBookDetail(catalogCard(it)) { page = "overview" }

        return
    }

    family?.page?.let { fullPage ->
        fullPage(appearance, back)

        return
    }

    val bar = NrTopBarSpec(family?.title ?: "Catalogue", onBack = if (family == null) null else back, actions = actions)

    NrScreen(if (family == null) NrFrame.Tab(bar) else NrFrame.Detail(bar), modifier = modifier) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (family == null) appearance.CatalogIndex(page == "families") { page =
                it } else family.example(appearance)
        }
    }
}

@Composable
private fun NrAppearance.CatalogIndex(components: Boolean, navigate: (String) -> Unit) {
    val appearance = this

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gutter = NrLayout.pageGutter(maxWidth)
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = gutter),
            verticalArrangement = Arrangement.spacedBy(NrSpace.lg),
        ) {
            item { appearance.CatalogNavigation(components) { navigate(if (it) "families" else "overview") } }

            if (components) {
                items(families, key = { it.title }) { entry -> CatalogLink(entry.title) { navigate(entry.title) } }
            } else {
                item { CatalogLink(LibraryGallery.title) { navigate(LibraryGallery.route) } }
                item { CatalogBooks({ navigate("roman/${it.title}") }, owner = appearance) }
                item { HistoryScene(owner = appearance) }
                item { CatalogLink(FieldFamily.title) { navigate(FieldFamily.title) } }
            }
        }
    }
}

@Preview
@Composable
private fun CatalogPreview() {
    NovelRealmTheme { CatalogScreen(null, {}) }
}
