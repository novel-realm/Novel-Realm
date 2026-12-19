package com.novelrealm.mobile.core.ui.paging

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/** A failed request keeps its cursor. Only an explicit retry can use it again, even after scrolling away and back. */
@Immutable
data class NextPage(val cursor: String? = null, val loading: Boolean = false, val error: UiText? = null) {
    val showFooter: Boolean get() = loading || error != null

    fun canStart(retry: Boolean = false): Boolean = !cursor.isNullOrBlank() && !loading && (error != null) == retry

    fun started() = NextPage(cursor, loading = true)

    fun failed(reason: UiText) = NextPage(cursor, error = reason)

    /** Do not request the same page forever when a server echoes the cursor it just received. */
    fun advanced(next: String?) = NextPage(next?.takeUnless { it == cursor })
}

@Composable
fun NextPageFooter(page: NextPage, retry: () -> Unit, modifier: Modifier = Modifier,
    owner: NrAppearance = materialAppearance()) {
    when {
        page.loading -> NrLoadingFooter(modifier, owner)
        page.error != null -> NrPageError(page.error.resolve(), retry, modifier)
    }
}
