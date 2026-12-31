package com.novelrealm.mobile.core.designsystem.social

import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens

/** The corner of a notification portrait in the bell and in Android's shade. */
internal object NrNoticeBadge {
    val portrait = NrAvatarSize.list
    val diameter = NrSize.iconCompact
    val glyph = NrSocialGeometry.badgeGlyph
    val offset = NrSpace.xs
    val ring = NrLayout.focusStroke
    val heart = NrLikeMark.Heart.icon to NrSharedTokens.Accents.crimson.base
}
