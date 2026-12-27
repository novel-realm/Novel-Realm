package com.novelrealm.mobile.feature.profile.paging

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable

// A recycled row restores saved state without checking the previous inputs of rememberSaveable.
@Composable
internal fun rememberProfileReveal(id: Long, marked: Boolean, revision: Any): MutableState<Boolean> =
    key(id, marked, revision) { rememberSaveable { mutableStateOf(false) } }
