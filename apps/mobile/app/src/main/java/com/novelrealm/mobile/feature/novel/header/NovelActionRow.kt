// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, MangaActionRow of app/src/main/java/eu/kanade/presentation/manga/components/
// MangaInfoHeader.kt.
// Modified for Novel Realm: the kit's HeaderAction, as the novel page of main drew it; the reviews of the community in
// place of the trackers, for which a novel the server does not know is linked first; the heart's haptic and the long
// press of the WebView that copies the page's address, as MangaScreen.kt of app/src/main/java/eu/kanade/tachiyomi/ui/
// manga/ wires them.
package com.novelrealm.mobile.feature.novel.header

import android.content.ClipData
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.HeaderAction
import com.novelrealm.mobile.core.designsystem.button.HeaderActionSpec
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.ContentAlpha
import com.novelrealm.mobile.feature.novel.reviews.ReviewsLink
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.launch

/** The community's figures of a novel the server knows: its rating and number of reviews. */
@Immutable
data class NovelFiguresLine(val serverNovelId: Long, val rating: Double?, val ratingCount: Long?)

/**
 * What the row shows of a novel: in the library or not, its next update and whether it was set by hand, the
 * community's figures, the address of its page on the site, which the WebView button opens, and its reviews while the
 * server does not know the novel.
 */
@Immutable
data class NovelActionFacts(
    val favorite: Boolean,
    val nextUpdate: Instant?,
    val customInterval: Boolean,
    val figures: NovelFiguresLine?,
    val webUrl: String?,
    val reviews: ReviewsLink = ReviewsLink(),
)

/** What the row does; [onEditCategories] is the long press of the heart, as Mihon. */
internal class NovelActionRowActions(
    val onFavorite: () -> Unit,
    val onEditCategories: () -> Unit,
    val onEditInterval: () -> Unit,
    val onReviews: () -> Unit,
    val onWebView: () -> Unit,
)

@Composable
internal fun NovelActionRow(facts: NovelActionFacts, actions: NovelActionRowActions) {
    val haptics = rememberNrHaptics()
    val colors = MaterialTheme.colorScheme
    val inactive = colors.onSurface.copy(alpha = ContentAlpha.DISABLED)
    val heart = if (facts.favorite) {
        HeaderActionSpec(stringResource(R.string.novel_in_library_label), Icons.Filled.Favorite, colors.primary,
            longClick = actions.onEditCategories,
            longClickLabel = stringResource(R.string.novel_manage_shelves_description))
    } else {
        HeaderActionSpec(stringResource(R.string.novel_add_to_library_label), Icons.Outlined.FavoriteBorder, inactive)
    }

    Row(Modifier.fillMaxWidth().padding(start = NrSpace.lg, top = NrSpace.sm, end = NrSpace.lg)) {
        HeaderAction(heart, {
            actions.onFavorite()
            haptics.longPress()
        }, Modifier.weight(1f))

        HeaderAction(HeaderActionSpec(nextUpdateLabel(facts.nextUpdate), Icons.Outlined.HourglassEmpty,
            if (facts.customInterval) colors.primary else inactive, enabled = facts.favorite), actions.onEditInterval,
            Modifier.weight(1f))
        HeaderAction(HeaderActionSpec(reviewsLabel(facts), Icons.Outlined.StarOutline, inactive,
            enabled = facts.figures != null || (facts.reviews.askable && !facts.reviews.asking)), actions.onReviews,
            Modifier.weight(1f))

        facts.webUrl?.let { url -> WebViewAction(url, inactive, actions.onWebView) }
    }
}

/** Mihon's WebView button: a tap opens the novel's page, a long press copies its address. */
@Composable
private fun RowScope.WebViewAction(url: String, tint: Color, onClick: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val spec = HeaderActionSpec(stringResource(R.string.explore_open_webview_label), Icons.Outlined.Public, tint,
        longClick = { scope.launch { clipboard.setClipEntry(ClipData.newPlainText(url, url).toClipEntry()) } },
        longClickLabel = stringResource(R.string.novel_copy_link_description))

    HeaderAction(spec, onClick, Modifier.weight(1f))
}

/** Mihon's days until the next expected update: soon, a number of days, or not applicable. */
@Composable
private fun nextUpdateLabel(nextUpdate: Instant?): String {
    val days = remember(nextUpdate) {
        nextUpdate?.let { ((it - Clock.System.now()).inWholeDays).coerceAtLeast(0).toInt() }
    }

    return when (days) {
        null -> stringResource(R.string.novel_interval_not_applicable_label)
        0 -> stringResource(R.string.novel_interval_soon_label)
        else -> pluralStringResource(R.plurals.novel_interval_days_count, days, days)
    }
}

@Composable
@ReadOnlyComposable
private fun reviewsLabel(facts: NovelActionFacts): String {
    val figures = facts.figures
    val rating = figures?.rating?.takeIf { (figures.ratingCount ?: 0) > 0 }

    return when {
        rating != null -> stringResource(R.string.novel_reviews_rating_label, rating)
        facts.reviews.asking -> stringResource(R.string.novel_reviews_asking_label)
        else -> stringResource(R.string.common_reviews_title)
    }
}
