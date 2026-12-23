package com.novelrealm.mobile.core.ui.composer

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrIconKind
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics

@Composable
internal fun SendButton(content: ComposerBarContent, onSend: () -> Unit) {
    val status = when {
        content.sending -> NrButtonStatus.Loading
        content.sendable -> NrButtonStatus.Ready
        else -> NrButtonStatus.Disabled
    }

    val icon = if (content.editing) Icons.Filled.Check else Icons.Filled.ArrowUpward

    NrIconButton(
        NrIconButtonSpec(content.sendLabel ?: stringResource(R.string.common_publish), icon, NrIconKind.Tonal, status),
        onSend)
}

@Composable
internal fun ConfirmSent(sending: Boolean, publishedId: Long?) {
    val haptics = rememberNrHaptics()
    var pending by remember { mutableStateOf(sending) }

    SideEffect(sending, publishedId) {
        if (pending && !sending && publishedId != null) haptics.confirm()
        pending = sending
    }
}
