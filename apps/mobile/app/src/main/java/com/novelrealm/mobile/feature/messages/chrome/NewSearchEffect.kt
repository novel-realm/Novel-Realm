package com.novelrealm.mobile.feature.messages.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Takes a list back to its top as the rows of another search [found] replace those it showed, and leaves it in place
 * when the member comes back to the same search. [found] is kept with the screen: a text, or a pair of simple values.
 */
@Composable
internal fun <T : Any> NewSearchEffect(found: T, toTop: () -> Unit) {
    var shown by rememberSaveable { mutableStateOf(found) }

    SideEffect(found) {
        if (found != shown) toTop()

        shown = found
    }
}
