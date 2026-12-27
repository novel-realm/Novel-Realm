package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.post
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.designsystem.veil.veilOf

/** The spoiler mark protects the discussion even when only the replies remain. */
fun SocialPostResponse.postVeil(revealed: Boolean): NrVeilReason? =
    veilOf(spoilerHidden, spoiler, mine, revealed)

/**
 * What a veiled post shows in place of its words and its media, whatever it carries: the one line of the veil,
 * « Au-delà de votre lecture · Afficher » or « Spoiler · Afficher ». Its author, its book and its actions stay.
 */
@Composable
fun PostVeil(reason: NrVeilReason, reveal: () -> Unit, modifier: Modifier = Modifier) {
    NrSpoilerLine(reason, reveal, modifier, MaterialTheme.typography.post)
}

/** A run of veiled posts folded into one line, « 3 publications au-delà de votre lecture · Afficher ». */
@Composable
fun VeiledRun(count: Int, expand: () -> Unit, modifier: Modifier = Modifier) {
    NrSpoilerLine(pluralStringResource(R.plurals.ui_post_beyond_count, count, count), expand,
        modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.md), MaterialTheme.typography.post)
}
