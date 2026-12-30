// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.shape

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Radius

object NrShape {
    val material = Shapes()
    val none = RoundedCornerShape(Radius.none)
    val fine = RoundedCornerShape(NrSpace.hair)
    val tiny = material.extraSmall
    val small = material.small
    val medium = material.medium
    val editorPreview = RoundedCornerShape(14.dp)
    val large = material.large
    val hero = material.extraLarge
    val sheet = material.extraLarge.copy(bottomStart = CornerSize(Radius.none), bottomEnd = CornerSize(Radius.none))
    val pill = CircleShape
    val circle = CircleShape
}
