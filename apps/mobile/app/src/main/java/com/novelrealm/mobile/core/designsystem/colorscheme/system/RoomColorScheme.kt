package com.novelrealm.mobile.core.designsystem.colorscheme.system

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp

private const val ROOM_SHADE = 1f / 3f
private const val ROOM_CHOICE = 0.29f
private const val ROOM_CHOICE_INK = 0.5f

/**
 * A dark palette for a room built around a picture, such as the editor of a card: the ground a third darker than the
 * page, and what is chosen in a wash of the accent rather than its full container, so that the picture stays the only
 * vivid thing.
 */
internal fun ColorScheme.room(): ColorScheme {
    val ground = Color.Black.copy(alpha = ROOM_SHADE).compositeOver(background)

    return copy(background = ground, surface = ground,
        secondaryContainer = primary.copy(alpha = ROOM_CHOICE).compositeOver(ground),
        onSecondaryContainer = lerp(primary, Color.White, ROOM_CHOICE_INK))
}
