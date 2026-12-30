package com.novelrealm.mobile.core.designsystem.sheet

/**
 * [titled] false keeps the title for screen readers alone, for a sheet of actions that needs no heading; [handled]
 * draws over the title the bar that says the sheet drags down.
 */
data class NrSheetSpec(val title: String, val initiallyExpanded: Boolean = false, val allowPartial: Boolean = true,
    val dismissible: Boolean = true, val titled: Boolean = true, val handled: Boolean = false)
