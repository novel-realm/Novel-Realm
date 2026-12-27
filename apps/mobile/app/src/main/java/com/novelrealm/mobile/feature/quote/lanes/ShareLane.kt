package com.novelrealm.mobile.feature.quote.lanes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.editor.NrDestination
import com.novelrealm.mobile.core.designsystem.editor.NrDestinationSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.quote.forge.ForgeAction
import com.novelrealm.mobile.feature.quote.forge.QuoteLink
import com.novelrealm.mobile.feature.quote.forge.SendTarget
import com.novelrealm.mobile.feature.quote.sharing.ShareHooks
import com.novelrealm.mobile.feature.quote.stage.StageContext

/** The destinations of the card: the stories, the gallery, the clipboard, the feed, and every other app. */
@Composable
internal fun ShareLane(context: StageContext, hooks: ShareHooks, modifier: Modifier = Modifier) {
    val state = context.state
    val instagram = remember(state.instagram) { state.instagram?.asImageBitmap() }
    val story = stringResource(R.string.quote_share_story_label)
    val gallery = stringResource(R.string.quote_share_gallery_label)
    val copy = stringResource(R.string.common_copy)
    val publishLabel = stringResource(R.string.common_publish)
    val view = stringResource(R.string.quote_share_view_label)
    val more = stringResource(R.string.quote_share_more_label)
    val post = (state.quote as? QuoteLink.Saved)?.postId
    val send = { target: SendTarget -> context.onAction(ForgeAction.Send(target)) }
    val spec = { label: String, target: SendTarget ->
        NrDestinationSpec(label, enabled = state.canShare, busy = state.sending == target)
    }

    Row(modifier.fillMaxWidth().padding(horizontal = NrSpace.lg), Arrangement.SpaceEvenly,
        Alignment.CenterVertically) {
        if (instagram != null) {
            NrDestination(spec(story, SendTarget.STORY).copy(picture = instagram), { send(SendTarget.STORY) })
        }

        NrDestination(spec(gallery, SendTarget.GALLERY).copy(icon = Icons.Outlined.Download), hooks.onSave)
        NrDestination(spec(copy, SendTarget.COPY).copy(icon = Icons.Outlined.ContentCopy),
            { send(SendTarget.COPY) })

        when {
            post == null -> NrDestination(spec(publishLabel, SendTarget.PUBLISH).copy(icon = Icons.Outlined.Public,
                enabled = state.canPublish), hooks.onPublish)
            else -> NrDestination(NrDestinationSpec(view, Icons.AutoMirrored.Outlined.OpenInNew),
                { hooks.onOpenPost(post) })
        }

        NrDestination(spec(more, SendTarget.MORE).copy(icon = Icons.Outlined.Share), { send(SendTarget.MORE) })
    }
}
