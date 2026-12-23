// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.

package com.novelrealm.mobile.core.designsystem.appbar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.keyboard.FocusWhenResumed
import com.novelrealm.mobile.core.designsystem.theme.ContentAlpha
import com.novelrealm.mobile.core.designsystem.theme.searchInput

@OptIn(ExperimentalMaterial3Api::class)
data class SearchToolbarOptions(val titleContent: @Composable () -> Unit = {}, val navigateUp: (() -> Unit)? = null,
    val searchEnabled: Boolean = true, val placeholderText: String? = null, val onSearch: (String) -> Unit = {},
    val onClickCloseSearch: (() -> Unit)? = null, val actions: @Composable RowScope.() -> Unit = {},
    val scrollBehavior: TopAppBarScrollBehavior? = null, val windowInsets: WindowInsets? = null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchToolbar(searchQuery: String?, onChangeSearchQuery: (String?) -> Unit, modifier: Modifier = Modifier,
    options: SearchToolbarOptions = SearchToolbarOptions()) {
    val onClickCloseSearch = options.onClickCloseSearch ?: { onChangeSearchQuery(null) }
    val focus = remember { FocusRequester() }
    BackHandler(enabled = searchQuery != null, onBack = onClickCloseSearch)
    AppBar(titleContent = {
        if (searchQuery == null) {
            options.titleContent()
        } else {
            SearchInput(searchQuery, onChangeSearchQuery, focus,
                SearchFieldActions(options.placeholderText ?: stringResource(R.string.common_search),
                options.onSearch))
        }
    }, modifier = modifier, options = AppBarOptions(navigateUp = if (
        searchQuery == null) options.navigateUp else onClickCloseSearch, actions = {
        if (options.searchEnabled && searchQuery == null) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_search), Icons.Rounded.Search),
                { onChangeSearchQuery("") })
        } else if (options.searchEnabled && !searchQuery.isNullOrEmpty()) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.kit_search_clear_description), Icons.Rounded.Close),
                {
                    onChangeSearchQuery("")
                    focus.requestFocus()
                })
        }

        options.actions(this)
    }, scrollBehavior = options.scrollBehavior, windowInsets = options.windowInsets))
}


private data class SearchFieldActions(val placeholder: String, val submit: (String) -> Unit)

@Composable
private fun SearchInput(searchQuery: String, onChangeSearchQuery: (String?) -> Unit, focus: FocusRequester,
    actions: SearchFieldActions) {
    val keyboard = LocalSoftwareKeyboardController.current
    val manager = LocalFocusManager.current
    val style = MaterialTheme.typography.searchInput.copy(color = MaterialTheme.colorScheme.onBackground)
    val field = rememberDraftFieldState(searchQuery)
    val typed = field.value.text

    BasicTextField(field.value, { field.edit(it)?.let(onChangeSearchQuery) },
        Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = actions.placeholder },
        textStyle = style, singleLine = true, cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            if (typed.isNotBlank()) { actions.submit(typed); manager.clearFocus(); keyboard?.hide() }
        }), decorationBox = { inner -> Box {
            if (typed.isEmpty()) Text(actions.placeholder, Modifier.alpha(ContentAlpha.SECONDARY),
                style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant), maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            inner()
        } })
    FocusWhenResumed(focus, asked = remember { searchQuery.isEmpty() })
}
