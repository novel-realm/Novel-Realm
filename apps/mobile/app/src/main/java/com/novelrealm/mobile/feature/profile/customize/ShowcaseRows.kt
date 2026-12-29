package com.novelrealm.mobile.feature.profile.customize

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.excerpt.excerpt
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover

private const val EXCERPT_LENGTH = 60

/** The favourite novels, as their covers, and the pinned quote, as its first words. */
@Composable
internal fun ShowcaseRows(state: CustomizeUiState, navigation: CustomizeNavigation) {
    val profile = state.profile
    val novels = profile?.showcase.orEmpty()

    val covers: (@Composable () -> Unit)? = if (novels.isEmpty()) null else {
        { FavoriteCovers(novels.map { it.coverImageUrl to it.title }) }
    }

    TextPreferenceWidget(stringResource(R.string.profile_favorite_novels_title), options = PreferenceOptions(
        subtitle = stringResource(R.string.profile_none_label).takeIf { novels.isEmpty() },
        icon = Icons.Outlined.Bookmarks, widget = covers),
        onPreferenceClick = profile?.let { { navigation.onShowcase(it.member.id) } })

    val quote = state.pinned?.content?.quotedText?.let {
        stringResource(R.string.profile_quote_text, it.excerpt(EXCERPT_LENGTH))
    }

    TextPreferenceWidget(stringResource(R.string.profile_pinned_quote_title), options = PreferenceOptions(
        subtitle = quote ?: stringResource(R.string.profile_none_label),
        icon = Icons.Outlined.PushPin), onPreferenceClick = navigation.onPinned)
}

@Composable
private fun FavoriteCovers(covers: List<Pair<String?, String>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(NrLayout.gridGap)) {
        covers.forEach { (url, title) ->
            NovelCover(url, title, Modifier.width(NrSize.iconState), CoverFrame(shape = NrShape.tiny,
                fallbackTitle = title, artworkKey = title))
        }
    }
}
