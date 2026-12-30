package com.novelrealm.mobile.core.designsystem.color

import androidx.compose.ui.graphics.Color

/** Fixed pigments for image compositing, masks and artwork that must stay independent of the app theme. */
object NrPigment {
    val transparent = Color.Transparent
    val black = Color.Black
    val white = Color.White
    val artworkPlaceholder = Color(0x1F888888)
    val inherit = Color.Unspecified

    /** Once around the hues, for the way to any colour. */
    internal val rainbow = listOf(Color(0xFFA045D6), Color(0xFFD64545), Color(0xFFD6A045), Color(0xFF8FD645),
        Color(0xFF45D6D1), Color(0xFF4583D6), Color(0xFFA045D6))

    internal val lightPaper = Color(0xFFFDFDFD)
    internal val lightInk = Color(0xFF1A1A1E)
    internal val sepiaPaper = Color(0xFFF4ECD8)
    internal val sepiaInk = Color(0xFF433422)
    internal val darkPaper = Color(0xFF17171B)
    internal val darkInk = Color(0xFFD6D6DB)
    internal val oledInk = Color(0xFFBFBFC6)

    fun argb(value: Int): Color = Color(value)
}

/** The reading canvas and its contrast pair, shared by the reader and the settings preview. */
enum class NrPaper(val background: Color, val ink: Color) {
    Light(NrPigment.lightPaper, NrPigment.lightInk),
    Sepia(NrPigment.sepiaPaper, NrPigment.sepiaInk),
    Dark(NrPigment.darkPaper, NrPigment.darkInk),
    Oled(Color.Black, NrPigment.oledInk),
}
