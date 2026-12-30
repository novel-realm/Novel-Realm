package com.novelrealm.mobile.core.ui.card.alone

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrPairedPill
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillPair
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

private const val STACKED_FROM = 1.4f

/** What the two buttons under a card do, the one under way, and whether this card is [downloaded] already. */
data class CardExits(val onShare: () -> Unit, val onDownload: () -> Unit, val sharing: Boolean = false,
    val downloading: Boolean = false, val downloaded: Boolean = false) {

    @Composable
    internal fun pills(): List<NrPairedPill> {
        val share = NrPillSpec(stringResource(R.string.common_share), NrPillStyle.Glass, sharing,
            size = NrPillSize.Action, icon = Icons.Outlined.Share)
        val label = if (downloaded) R.string.ui_download_complete_state else R.string.common_download
        val download = NrPillSpec(stringResource(label), NrPillStyle.Accent, downloading, size = NrPillSize.Action,
            icon = if (downloaded) Icons.Outlined.Check else Icons.Outlined.FileDownload, done = downloaded)

        return listOf(NrPairedPill(share, onShare), NrPairedPill(download, onDownload))
    }
}

/** Large labels can stack, except on short screens where the buttons would cover the card. */
@Composable
fun CardFoot(exits: CardExits, modifier: Modifier = Modifier, first: (@Composable (Modifier) -> Unit)? = null) {
    val (share, download) = exits.pills()
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val foot = modifier.navigationBarsPadding().padding(horizontal = NrSpace.lg)
        .padding(bottom = NrSpace.lg + NrSpace.hair)
    val gap = Arrangement.spacedBy(NrSpace.md)

    if (height < NrSocialGeometry.shortScreenHeight) {
        Row(foot.horizontalScroll(rememberScrollState()), gap, Alignment.CenterVertically) {
            first?.invoke(Modifier)
            NrPillButton(share.spec, share.onClick)
            NrPillButton(download.spec, download.onClick)
        }
    } else {
        Column(foot.widthIn(max = NrLayout.formWidth), gap) {
            first?.invoke(Modifier.fillMaxWidth())

            if (LocalDensity.current.fontScale < STACKED_FROM) NrPillPair(share, download)
            else for (pill in listOf(share, download)) NrPillButton(pill.spec, pill.onClick, Modifier.fillMaxWidth())
        }
    }
}
