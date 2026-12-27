package com.novelrealm.mobile.core.designsystem.row

import androidx.compose.ui.unit.Dp

/** A row of a list; [minHeight] replaces the least height the kit gives its lines, such as for Mihon's 64 dp rows. */
data class NrRowSpec(
    val title: String,
    val supporting: String? = null,
    val overline: String? = null,
    val onClick: (() -> Unit)? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val onLongClick: (() -> Unit)? = null,
    val subdued: Boolean = false,
    val clickLabel: String? = null,
    val minHeight: Dp? = null,
    val prominent: Boolean = false,
)
