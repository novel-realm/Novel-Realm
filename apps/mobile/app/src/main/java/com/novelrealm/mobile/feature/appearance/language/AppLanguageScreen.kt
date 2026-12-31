// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.appearance.language

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceRow
import com.novelrealm.mobile.core.designsystem.choice.NrRadioRow
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec

/**
 * Mihon's « App language »: the system's language first, then each language by its own name, with its name in the
 * current language under it. A tap applies it at once and the screen comes back in the new language.
 */
@Composable
internal fun AppLanguageScreen(navigation: AppLanguageNavigation, modifier: Modifier = Modifier,
    viewModel: AppLanguageViewModel = viewModel(factory = AppLanguageViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current

    AppLanguageContent(state, { action ->
        when (action) {
            AppLanguageAction.Back -> navigation.onBack()
            is AppLanguageAction.Choose -> {
                viewModel.onAction(action)

                // Android 13 and later recreate the activity themselves when the app's language changes.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) activity?.recreate()
            }
        }
    }, modifier)
}

@Composable
internal fun AppLanguageContent(uiState: AppLanguageUiState, onAction: (AppLanguageAction) -> Unit,
    modifier: Modifier = Modifier) {
    val title = stringResource(R.string.appearance_language_title)

    NrScreen(NrFrame.Detail(NrTopBarSpec(title, onBack = { onAction(AppLanguageAction.Back) })),
        modifier) { padding ->
        LanguageList(uiState, { onAction(AppLanguageAction.Choose(it)) }, padding, Modifier.fillMaxSize())
    }
}

@Composable
private fun LanguageList(state: AppLanguageUiState, choose: (String?) -> Unit, padding: PaddingValues,
    modifier: Modifier = Modifier) {
    val current = LocalConfiguration.current.locales[0]
    val system = stringResource(R.string.appearance_language_system_label)

    LazyColumn(modifier.selectableGroup(), contentPadding = padding) {
        item(key = "system") { NrRadioRow(NrChoiceRow(system), state.chosen == null, { choose(null) }) }
        items(state.languages, key = { it }) { tag ->
            val name = languageName(tag, current)

            NrRadioRow(NrChoiceRow(name.own, name.translated), state.chosen == tag, { choose(tag) })
        }
    }
}
