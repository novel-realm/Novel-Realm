package com.novelrealm.mobile.core.ui.sendto

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarCell
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarMark
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.color.raisedColor
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.scroll.StayAtTopEffect
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetActions
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme

/** The sheet of « Partager » a quote: the [people] first, then the Fil and the other apps. */
@Composable
internal fun ColumnScope.QuoteShareContent(people: List<Recipient>, actions: QuoteShareActions, close: () -> Unit) {
    val feed = if (actions.published) R.string.feed_published_view_label else R.string.feed_publish_to_feed_label
    val rows = listOfNotNull(
        actions.feed?.let { NrMenuItemSpec(stringResource(feed), it, Icons.Filled.Article) },
        NrMenuItemSpec(stringResource(R.string.quote_share_other_label), actions.other, Icons.Outlined.Share),
    )

    NrSheetActions(rows, close) {
        ShareRecipients(people, actions.send)
        NrDivider(Modifier.padding(bottom = NrSpace.sm))
    }
}

/** [feed] publishes the quote, or opens its post once it is [published]: the server refuses a second post. */
internal class QuoteShareActions(val send: (Recipient?) -> Unit, val feed: (() -> Unit)?, val other: () -> Unit,
    val published: Boolean = false)

@Composable
private fun ShareRecipients(people: List<Recipient>, send: (Recipient?) -> Unit) {
    val inset = NrSpace.sm + NrSpace.hair
    val row = rememberLazyListState()

    StayAtTopEffect(row, people)
    LazyRow(Modifier.fillMaxWidth(), row, PaddingValues(inset, NrSpace.sm, inset, NrSpace.lg + NrSpace.hair),
        horizontalArrangement = Arrangement.SpaceBetween) {
        items(people, key = { it.id }) { person ->
            RecipientCell(person, NrAvatarMark.Action) { send(person) }
        }

        item(key = "search") {
            val colors = MaterialTheme.colorScheme
            val search = Modifier.clip(NrShape.medium).clickable(role = Role.Button) { send(null) }

            NrAvatarCell(stringResource(R.string.quote_share_search_label), search) {
                Box(Modifier.size(NrAvatarSize.card).background(raisedColor(), NrShape.circle),
                    contentAlignment = Alignment.Center) {
                    NrIcon(NrIconSpec(Icons.Filled.Search), tint = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Preview(name = "Light", widthDp = 411)
@Preview(name = "Dark", widthDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "fr")
@Preview(name = "Large text", widthDp = 320, fontScale = 2f)
@Composable
private fun QuoteSharePreview() {
    NovelRealmTheme {
        val names = listOf("Kaito", "Timeloop", "Inkwell", "Nox")
        val people = names.mapIndexed { index, name -> Recipient(index.toLong(), name, null) }

        Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            QuoteShareContent(people, QuoteShareActions({}, {}, {})) {}
        }
    }
}
