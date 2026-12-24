package com.novelrealm.mobile.feature.auth.form

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.brand.NrQuill
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

private val BAR_QUILL = 28.dp

@Composable
internal fun AuthAction(mode: AuthFormMode, notice: AuthNotice?, busy: Boolean, onClick: () -> Unit) {
    val status = if (busy) NrButtonStatus.Loading else NrButtonStatus.Ready

    Column(Modifier.fillMaxWidth()) {
        AuthNoticeSlot(notice)
        NrButton(NrButtonSpec(stringResource(mode.title), state = status), onClick,
            Modifier.fillMaxWidth().height(NrSize.field))
    }
}

@Composable
private fun AuthNoticeSlot(notice: AuthNotice?) {
    val motion = materialAppearance().motion

    AnimatedContent(notice, Modifier.fillMaxWidth(), label = "auth notice", transitionSpec = {
        (fadeIn(motion.effect()) togetherWith fadeOut(motion.effect())) using SizeTransform(clip = false) { _, _ ->
            motion.effect()
        }
    }) { shown ->
        if (shown != null) NoticeRow(shown, Modifier.padding(bottom = NrSpace.md))
    }
}

@Composable
private fun NoticeRow(notice: AuthNotice, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = if (notice.error) colors.error else colors.onSurfaceVariant
    val ground = if (notice.error) colors.errorContainer else colors.surfaceVariant

    Row(modifier.fillMaxWidth().background(ground, NrShape.medium).padding(NrSpace.md)
        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        val icon = if (notice.error) Icons.Outlined.ErrorOutline else Icons.Outlined.Info
        CompositionLocalProvider(LocalContentColor provides ink) {
            NrIcon(NrIconSpec(icon, size = NrSize.iconInline))
            NrText(NrTextRole.Secondary, notice.message)
        }
    }
}

/** Back to the brand at one end, the other form at the other. */
@Composable
internal fun AuthBar(mode: AuthFormMode, enabled: Boolean, onBack: () -> Unit, onSwitch: () -> Unit) {
    val status = if (enabled) NrButtonStatus.Ready else NrButtonStatus.Disabled

    Box(Modifier.fillMaxWidth().height(NrSize.bar)) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_back), Icons.AutoMirrored.Outlined.ArrowBack,
            state = status), onBack, Modifier.align(Alignment.CenterStart).padding(start = NrSpace.sm))
        NrQuill(BAR_QUILL, Modifier.align(Alignment.Center))
        NrButton(NrButtonSpec(stringResource(mode.switchLabel), NrButtonKind.Text, status), onSwitch,
            Modifier.align(Alignment.CenterEnd).padding(end = NrSpace.md))
    }
}

/** The question of a member who lost their password: a tap answers it there. */
@Composable
internal fun AuthHelp(modifier: Modifier = Modifier) {
    var answered by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        // The button keeps a margin around its label, which starts at the edge of the fields.
        NrButton(NrButtonSpec(stringResource(R.string.account_password_forgot_label), NrButtonKind.Text),
            { answered = !answered }, Modifier.offset(x = -NrSpace.md))

        if (answered) NrText(NrTextRole.Secondary, stringResource(R.string.account_password_reset_unavailable_message))
    }
}
