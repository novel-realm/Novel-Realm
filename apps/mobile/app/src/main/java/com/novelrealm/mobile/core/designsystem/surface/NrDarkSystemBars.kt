package com.novelrealm.mobile.core.designsystem.surface

import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable

/** Light icons on the status and navigation bars while a screen that is always dark shows, whatever the theme. */
@Composable
@NonRestartableComposable
fun NrDarkSystemBars(hidden: NrHiddenBars = NrHiddenBars.NONE) =
    NrSystemBars(NrBarsLook(lightBackground = false, hidden))
