package com.novelrealm.mobile.feature.forge.view

import com.novelrealm.mobile.core.designsystem.palette.NrHsv
import com.novelrealm.mobile.feature.forge.edit.CardTint

/** What opens over the tools of La Forge, one at a time. */
internal sealed interface ForgeLayer {
    data object Styles : ForgeLayer

    data object Paintings : ForgeLayer

    /** What can be done with the member's style [id]. */
    data class Menu(val id: String) : ForgeLayer

    data class Rename(val id: String) : ForgeLayer

    data object Correction : ForgeLayer

    /** The free choice of a colour, in place of the page it was opened from; [touched] once one was taken there. */
    data class Picker(val target: CardTint, val color: NrHsv, val touched: Boolean = false) : ForgeLayer
}
