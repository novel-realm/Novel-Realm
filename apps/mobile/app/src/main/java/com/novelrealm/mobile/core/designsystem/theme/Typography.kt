// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Typography = Typography()

val Typography.headerAction: TextStyle
    get() = labelLarge.copy(fontSize = 12.sp)

val Typography.preferenceTitle: TextStyle
    get() = titleLarge.copy(fontSize = 16.sp)

val Typography.searchInput: TextStyle
    get() = titleMedium.copy(fontWeight = FontWeight.Normal, fontSize = 18.sp)

val Typography.tabBadge: TextStyle
    get() = labelLarge.copy(fontSize = 10.sp)

val Typography.header: TextStyle
    @Composable @ReadOnlyComposable get() = bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold)

/** The labels of an editor, set tighter than those of a page: its parts, its tiles, its tools and its two actions. */
val Typography.segment: TextStyle
    get() = labelLarge.copy(fontSize = 13.sp, letterSpacing = 0.sp)

val Typography.tileName: TextStyle
    get() = labelMedium.copy(letterSpacing = 0.sp)

val Typography.toolName: TextStyle
    get() = labelMedium.copy(letterSpacing = TOOL_SPACING)

val Typography.largeAction: TextStyle
    get() = labelLarge.copy(fontSize = 15.sp)

private val TOOL_SPACING = 0.3.sp
private val POST_SIZE = 15.sp
private val POST_LINE = 20.sp
private val FOCUS_SIZE = 17.sp
private val FOCUS_LINE = 25.sp
private val MESSAGE_HEADING_LINE = 22.sp

val Typography.postWords: TextStyle
    get() = bodyLarge.copy(lineHeight = 23.sp, letterSpacing = 0.sp)

val Typography.postMeta: TextStyle
    get() = bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp)

val Typography.post: TextStyle
    get() = bodyLarge.copy(fontSize = POST_SIZE, lineHeight = POST_LINE, fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp)

/** The name of a post's author in a timeline and on a reply. */
val Typography.postName: TextStyle get() = post.copy(fontWeight = FontWeight.SemiBold)

val Typography.postFocus: TextStyle
    get() = bodyLarge.copy(fontSize = FOCUS_SIZE, lineHeight = FOCUS_LINE, fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp)

val Typography.commentBody: TextStyle
    get() = bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp)

val Typography.gifBadge: TextStyle
    get() = labelSmall.copy(fontSize = 9.sp)

val Typography.bookHeading: TextStyle
    get() = titleLarge.copy(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)

val Typography.messageHeading: TextStyle
    get() = postFocus.copy(lineHeight = MESSAGE_HEADING_LINE)
