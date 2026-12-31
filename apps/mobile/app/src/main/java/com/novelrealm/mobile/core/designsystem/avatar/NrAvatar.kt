package com.novelrealm.mobile.core.designsystem.avatar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Accents
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import java.text.BreakIterator
import java.util.Locale

private val swatches = listOf(Accents.violet, Accents.azure, Accents.emerald, Accents.amber, Accents.ember,
    Accents.crimson)
internal const val INITIAL_SCALE = 0.42f

internal fun avatarColorIndex(key: Int, count: Int): Int = Math.floorMod(key, count)

internal fun avatarBackground(key: Int) = swatches[avatarColorIndex(key, swatches.size)].inkLight

internal fun avatarInitial(name: String?): String {
    val value = name.orEmpty().trim()

    if (value.isEmpty()) return "?"

    val characters = BreakIterator.getCharacterInstance(Locale.ROOT)
    characters.setText(value)

    return value.substring(0, characters.next()).uppercase(Locale.ROOT)
}

@Composable
fun NrAvatar(avatar: NrAvatarSpec, modifier: Modifier = Modifier, picture: @Composable (BoxScope.() -> Unit)? = null) =
    materialAppearance().NrAvatar(avatar, modifier, picture)

/** The member's initial on their colour, or their [picture] on that colour in its place, never under it. */
@Composable
fun NrAppearance.NrAvatar(avatar: NrAvatarSpec, modifier: Modifier = Modifier,
    picture: @Composable (BoxScope.() -> Unit)? = null) {
    val ink = this.colors.onMedia
    val color = avatarBackground(avatar.colorKey)

    Box(modifier.size(avatar.size).clip(NrShape.circle).background(color).clearAndSetSemantics {
        avatar.description?.let { contentDescription = it }
    }, contentAlignment = Alignment.Center) {
        if (picture != null) {
            picture()
        } else {
            Text(avatarInitial(avatar.name), color = ink, fontWeight = FontWeight.SemiBold,
                fontSize = (avatar.size.value * INITIAL_SCALE).sp, maxLines = 1)
        }
    }
}
