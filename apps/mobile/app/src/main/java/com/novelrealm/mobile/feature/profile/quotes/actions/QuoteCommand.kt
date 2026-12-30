package com.novelrealm.mobile.feature.profile.quotes.actions

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PublicOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec

/** What the owner does with one quote of their grid, from its lifted menu or from TalkBack. */
enum class QuoteCommand(@StringRes val label: Int, val icon: ImageVector, val destructive: Boolean = false) {
    Pin(R.string.profile_quote_pin_label, Icons.Outlined.PushPin),
    Unpin(R.string.profile_quote_unpin_label, Icons.Outlined.PushPin),
    Publish(R.string.profile_quote_publish_label, Icons.Outlined.Public),
    Withdraw(R.string.profile_quote_withdraw_label, Icons.Outlined.PublicOff),
    MarkSpoiler(R.string.profile_quote_mark_spoiler_label, Icons.Outlined.VisibilityOff),
    UnmarkSpoiler(R.string.profile_quote_unmark_spoiler_label, Icons.Outlined.Visibility),
    Share(R.string.common_share, Icons.Outlined.Share),
    Select(R.string.common_select, Icons.Outlined.CheckCircle),
    Delete(R.string.common_delete, Icons.Outlined.Delete, destructive = true),
}

/**
 * What the menu needs to know of a quote: whether it is [published], whether it is the [pinned] card, whether the
 * owner still has the [quote] itself, which publishing, marking and deleting act on, and whether it is a [spoiler].
 */
data class QuoteFacts(val published: Boolean, val pinned: Boolean, val quote: Boolean, val spoiler: Boolean = false)

/**
 * The actions of a quote, in the order of its menu. Only a publication can be pinned, as the profile pins a post: an
 * unpublished quote offers “Publish” in its place, and no pin it could not take.
 */
fun quoteCommands(facts: QuoteFacts): List<QuoteCommand> = buildList {
    addAll(publishingCommands(facts))

    if (facts.quote) add(if (facts.spoiler) QuoteCommand.UnmarkSpoiler else QuoteCommand.MarkSpoiler)

    add(QuoteCommand.Share)
    add(QuoteCommand.Select)

    if (facts.quote) add(QuoteCommand.Delete)
}

/** The pin of a publication, then publishing or withdrawing the quote. */
private fun publishingCommands(facts: QuoteFacts): List<QuoteCommand> = listOfNotNull(
    when {
        facts.pinned -> QuoteCommand.Unpin
        facts.published -> QuoteCommand.Pin
        else -> null
    },
    when {
        facts.published -> QuoteCommand.Withdraw
        facts.quote -> QuoteCommand.Publish
        else -> null
    },
)

@Composable
fun QuoteCommand.menuItem(onPick: (QuoteCommand) -> Unit): NrMenuItemSpec =
    NrMenuItemSpec(stringResource(label), { onPick(this) }, icon, destructive = destructive)

/** The same actions on the tile, for TalkBack, so that they need no long press. */
@Composable
fun QuoteCommand.accessibilityAction(onPick: (QuoteCommand) -> Unit): CustomAccessibilityAction =
    CustomAccessibilityAction(stringResource(label)) {
        onPick(this)
        true
    }
