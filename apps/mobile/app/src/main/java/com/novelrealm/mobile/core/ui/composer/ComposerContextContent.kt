package com.novelrealm.mobile.core.ui.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.excerpt.onRunningLines
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Immutable
data class ComposerContextContent(val icon: ImageVector?, val title: String, val snippet: String? = null)

@Composable
fun ComposerContextBar(content: ComposerContextContent, onCancel: () -> Unit, modifier: Modifier = Modifier,
    owner: NrAppearance = materialAppearance()) {
    val inset = content.icon == null
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(NrSocialGeometry.entryOffset, NrSocialGeometry.entryOffset,
        NrSocialGeometry.lineGap, NrSocialGeometry.lineGap)
    val panel = if (inset) Modifier.background(colors.surfaceContainerHigh, shape).padding(start = NrSpace.md)
        else Modifier

    Row(modifier.fillMaxWidth().then(panel), verticalAlignment = Alignment.CenterVertically) {
        if (content.icon != null) NrIcon(NrIconSpec(content.icon, size = NrSize.iconMeta))
        else Spacer(Modifier.size(NrSocialGeometry.quoteRule, NrSize.iconInline + NrSpace.hair)
            .background(colors.primary, NrShape.fine))

        Column(Modifier.weight(1f).padding(horizontal = if (inset) NrSocialGeometry.replyInset else NrSpace.sm)) {
            val ink = if (inset) NrTextOptions(color = colors.primary) else NrTextOptions()

            NrText(NrTextRole.Label, content.title, options = ink)
            content.snippet?.onRunningLines()?.takeIf(String::isNotEmpty)?.let {
                NrText(NrTextRole.Inherit, it, options = NrTextOptions(color = owner.colors.inkMuted, maxLines = 1,
                        overflow = TextOverflow.Ellipsis))
            }
        }

        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_cancel), Icons.Outlined.Close), onCancel,
            owner = owner)
    }
}

@Composable
internal fun FieldAffordances(onMention: (() -> Unit)?, onGif: (() -> Unit)?) {
    if (onMention != null) {
        NrIconButton(
            NrIconButtonSpec(stringResource(R.string.ui_composer_mention_description), Icons.Outlined.AlternateEmail),
            onMention)
    }

    if (onGif != null) NrIconButton(
        NrIconButtonSpec(stringResource(R.string.ui_composer_attach_gif_description), Icons.Outlined.GifBox), onGif)
}
