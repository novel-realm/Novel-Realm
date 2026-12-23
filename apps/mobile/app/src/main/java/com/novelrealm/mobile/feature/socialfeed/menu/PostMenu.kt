package com.novelrealm.mobile.feature.socialfeed.menu

import android.content.ClipData
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import kotlinx.coroutines.launch

private data class MenuRow(val label: UiText, val icon: ImageVector, val action: () -> Unit,
    val destructive: Boolean = false)

/**
 * The sheet a long press opens on a post, in place of a « … » on every row; a swipe down or a tap outside closes it.
 * One's own post: « Épingler au profil » for a card, « Télécharger », « Copier le texte », « Supprimer »; someone
 * else's: « Télécharger », « Copier le texte », « Masquer », « Mettre en sourdine », « Signaler », « Bloquer ». Under a
 * [veil] nothing leaves the post: neither « Télécharger » nor « Copier le texte ».
 */
@Composable
internal fun PostMenuSheet(post: SocialPostResponse, veil: NrVeilReason?, events: PostMenuEvents,
    onDismiss: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val clipLabel = stringResource(R.string.common_post_label)
    val copy = post.copyableText()?.takeIf { veil == null }?.let { text ->
        MenuRow(UiText.Resource(R.string.feed_copy_text_label), Icons.Outlined.ContentCopy, {
            scope.launch { clipboard.setClipEntry(ClipData.newPlainText(clipLabel, text).toClipEntry()) }
        })
    }

    val download = events.download?.takeIf { veil == null && post.downloadable }
        ?.let { MenuRow(UiText.Resource(R.string.common_download), Icons.Outlined.Download, it) }

    NrSheet(NrSheetSpec(stringResource(R.string.feed_post_actions_description), titled = false), onDismiss) {
        Spacer(Modifier.height(NrSpace.sm))
        menuRows(post, events, download, copy).forEach { row ->
        NrListRow(NrRowSpec(row.label.resolve(), onClick = {
                onDismiss()
                row.action()
            }, destructive = row.destructive), leading = { NrIcon(NrIconSpec(row.icon, null),
                Modifier.size(NrSize.iconAction)) })
        }

        Spacer(Modifier.navigationBarsPadding().height(NrSpace.sm))
    }
}

/** What the menu of a post does; an absent action is not offered. */
internal data class PostMenuEvents(
    val delete: () -> Unit,
    val hide: () -> Unit,
    val mute: () -> Unit,
    val report: () -> Unit,
    val block: () -> Unit,
    val pin: (() -> Unit)? = null,
    val download: (() -> Unit)? = null,
)

private fun menuRows(post: SocialPostResponse, events: PostMenuEvents, download: MenuRow?, copy: MenuRow?):
    List<MenuRow> {
    val pseudo = post.author.pseudo

    val pin = events.pin?.takeIf { post.kind == SocialPostKind.QUOTE && !post.attachmentDeleted }

    return if (post.mine) listOfNotNull(
        pin?.let { MenuRow(UiText.Resource(R.string.feed_pin_profile_label), Icons.Outlined.PushPin, it) },
        download,
        copy,
        MenuRow(UiText.Resource(R.string.common_delete), Icons.Outlined.Delete, events.delete, destructive = true),
    ) else listOfNotNull(
        download,
        copy,
        MenuRow(UiText.Resource(R.string.feed_hide_label), Icons.Outlined.VisibilityOff, events.hide),
        MenuRow(UiText.Resource(R.string.feed_mute_member_label, listOf(pseudo)),
            Icons.AutoMirrored.Outlined.VolumeOff, events.mute).takeUnless { post.author.deleted },
        MenuRow(UiText.Resource(R.string.common_report), Icons.Outlined.Flag, events.report),
        MenuRow(UiText.Resource(R.string.feed_block_member_label, listOf(pseudo)),
            Icons.Outlined.Block, events.block, destructive = true).takeUnless { post.author.deleted },
    )
}

/** A post that carries a card or images to save. */
internal val SocialPostResponse.downloadable: Boolean
    get() = !deleted && !attachmentDeleted &&
        (kind == SocialPostKind.QUOTE || content?.media.orEmpty().isNotEmpty())

/** The words a copy takes: the author's, else the quoted passage. */
private fun SocialPostResponse.copyableText(): String? =
    content?.let { it.text ?: it.quotedText ?: it.reviewText }?.takeIf { it.isNotBlank() }
