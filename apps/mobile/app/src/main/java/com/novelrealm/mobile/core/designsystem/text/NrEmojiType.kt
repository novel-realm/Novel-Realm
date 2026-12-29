package com.novelrealm.mobile.core.designsystem.text

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/** Square picker cells keep their line height independent of the surrounding message. */
object NrEmojiType {
    val stack = TextStyle(fontSize = 14.sp, lineHeight = 16.sp)
    val badge = TextStyle(fontSize = 16.sp, lineHeight = 16.sp)
    val quick = TextStyle(fontSize = 30.sp, lineHeight = 30.sp)
    val picker = TextStyle(fontSize = 28.sp, lineHeight = 28.sp)
    val reactor = TextStyle(fontSize = 22.sp, lineHeight = 26.sp)
}
