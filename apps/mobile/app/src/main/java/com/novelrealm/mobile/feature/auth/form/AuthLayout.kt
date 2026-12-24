package com.novelrealm.mobile.feature.auth.form

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.brand.NrBrandTitle
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

/**
 * The title and the fields hang from the bar, and the action rests on the keyboard, or at the bottom of the page
 * without one: only the action moves as the keyboard opens. Where they do not all fit, the fields scroll above it.
 */
@Composable
internal fun AuthLayout(frame: AuthFrame, modifier: Modifier = Modifier, fields: @Composable () -> Unit) {
    val column = Modifier.widthIn(max = NrLayout.formWidth).fillMaxWidth().padding(horizontal = NrSpace.xxl)

    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        frame.bar()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).then(column).padding(top = NrSpace.sm)) {
            NrBrandTitle(frame.title, Modifier.padding(bottom = NrSpace.xxl))
            fields()
        }

        Box(column.padding(vertical = NrSpace.md)) { frame.action() }
    }
}

/** What stands around the fields. */
internal class AuthFrame(val title: String, val bar: @Composable () -> Unit, val action: @Composable () -> Unit)
