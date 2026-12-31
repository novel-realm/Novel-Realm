package com.novelrealm.mobile.core.ui.postcaption

import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.designsystem.veil.NrVeilPlacement
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.designsystem.veil.NrVeilUiState

/** The spoiler mark protects the discussion even when only the replies remain. */
fun SocialPostResponse.postVeil(revealed: Boolean): NrVeilReason? =
    NrVeilUiState(spoilerHidden, spoiler, mine, revealed).reason

/**
 * What a veiled post shows in place of its words and its media, whatever it carries: the one line of the veil,
 * « Au-delà de votre lecture · Afficher » or « Spoiler · Afficher ». Its author, its book and its actions stay.
 */
@Composable
@NonRestartableComposable
fun PostVeil(reason: NrVeilReason, reveal: () -> Unit, modifier: Modifier = Modifier) {
    NrSpoilerLine(reason, reveal, modifier, NrVeilPlacement.Post)
}
