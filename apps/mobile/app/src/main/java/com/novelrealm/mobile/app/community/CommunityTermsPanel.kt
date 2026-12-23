package com.novelrealm.mobile.app.community

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.CommunityTerms
import com.novelrealm.mobile.core.ui.error.toUiText
import kotlinx.coroutines.launch

@Composable
internal fun CommunityTermsPanel(terms: CommunityTerms, accept: suspend () -> ApiResult<Unit>) {
    val pending by terms.pending.collectAsStateWithLifecycle()
    val answer = pending ?: return
    var accepting by remember(answer) { mutableStateOf(false) }
    var failure by remember(answer) { mutableStateOf<UiText?>(null) }
    val scope = rememberCoroutineScope()
    val submit = {
        if (!accepting) {
            accepting = true
            scope.launch {
                failure = (accept() as? ApiResult.Error)?.toUiText()
                accepting = false

                if (failure == null) terms.finish(answer, true)
            }
        }
    }

    RulesSheet(accepting, failure, submit) { if (!accepting) terms.finish(answer, false) }
}

@Composable
private fun RulesSheet(accepting: Boolean, failure: UiText?, accept: () -> Unit, leave: () -> Unit) {
    val rules = listOf(stringResource(R.string.feed_rule_kindness),
        stringResource(R.string.feed_rule_spoilers),
        stringResource(R.string.feed_rule_content),
        stringResource(R.string.feed_rule_reports))
    NrSheet(NrSheetSpec(
        stringResource(R.string.feed_community_rules_title),
        allowPartial = false, dismissible = !accepting,
    ), leave) {
        Column(Modifier.verticalScroll(rememberScrollState())
            .padding(horizontal = NrSpace.lg).padding(bottom = NrSpace.lg),
            verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
            rules.forEach { NrText(NrTextRole.Body, it) }

            failure?.let { NrText(NrTextRole.Secondary, it.resolve()) }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
                NrPillButton(NrPillSpec(stringResource(R.string.feed_rules_later_label),
                    NrPillStyle.Muted), leave, Modifier.fillMaxWidth())
                NrPillButton(NrPillSpec(stringResource(R.string.feed_rules_accept_label),
                    busy = accepting), accept, Modifier.fillMaxWidth())
            }
        }
    }
}
