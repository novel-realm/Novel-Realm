package com.novelrealm.mobile.feature.socialfeed.menu

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.textToCopy
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.activity.photos
import com.novelrealm.mobile.core.ui.postmenu.AuthorOptions
import com.novelrealm.mobile.core.ui.postmenu.AuthorPostSheet
import com.novelrealm.mobile.core.ui.postmenu.PostActionSheet
import com.novelrealm.mobile.core.ui.postmenu.copyOption

@Composable
internal fun PostMenuSheet(post: SocialPostResponse, veil: NrVeilReason?, events: PostMenuEvents,
    exit: NrSheetExit) {
    val download = events.download?.takeIf { veil == null && post.downloadable }
        ?.let { NrMenuItemSpec(stringResource(R.string.common_download), it, Icons.Outlined.Download) }

    if (post.mine) {
        val pin = events.pin?.takeIf { post.kind == SocialPostKind.QUOTE && !post.attachmentDeleted }
            ?.let { NrMenuItemSpec(stringResource(R.string.feed_pin_profile_label), it, Icons.Outlined.PushPin) }

        val options = AuthorOptions(events.edit, events.delete, listOfNotNull(pin, download))

        AuthorPostSheet(post, post.textToCopy, options, exit)
    } else {
        val copy = if (veil == null) copyOption(post.textToCopy) else null

        PostActionSheet(otherOptions(post, events, download, copy), exit)
    }
}

internal data class PostMenuEvents(
    val delete: () -> Unit,
    val hide: () -> Unit,
    val mute: () -> Unit,
    val report: () -> Unit,
    val block: () -> Unit,
    val edit: () -> Unit,
    val pin: (() -> Unit)? = null,
    val download: (() -> Unit)? = null,
)

@Composable
@ReadOnlyComposable
private fun otherOptions(post: SocialPostResponse, events: PostMenuEvents, download: NrMenuItemSpec?,
    copy: NrMenuItemSpec?): List<NrMenuItemSpec> {
    val pseudo = post.author.pseudo

    return listOfNotNull(
        download,
        copy,
        NrMenuItemSpec(stringResource(R.string.feed_hide_label), events.hide, Icons.Outlined.VisibilityOff),
        NrMenuItemSpec(stringResource(R.string.feed_mute_member_label, pseudo), events.mute,
            Icons.AutoMirrored.Outlined.VolumeOff).takeUnless { post.author.deleted },
        NrMenuItemSpec(stringResource(R.string.common_report), events.report, Icons.Outlined.Flag),
        NrMenuItemSpec(stringResource(R.string.feed_block_member_label, pseudo), events.block,
            Icons.Outlined.Block, destructive = true).takeUnless { post.author.deleted },
    )
}

/** A post that carries a card or images to save. */
internal val SocialPostResponse.downloadable: Boolean
    get() = !deleted && !attachmentDeleted &&
        (kind == SocialPostKind.QUOTE || content?.photos.orEmpty().isNotEmpty())
