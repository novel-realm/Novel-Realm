package com.novelrealm.mobile.core.designsystem.choice

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.field.NrSearchEvents
import com.novelrealm.mobile.core.designsystem.field.NrSearchField
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.row.NrStickySection
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import java.text.Normalizer
import java.util.Locale

enum class NrPickerMode { Single, Multiple, Mixed }

data class NrPickerRow(val id: String, val label: String, val state: ToggleableState = ToggleableState.Off,
    val supporting: String? = null, val section: String? = null, val enabled: Boolean = true,
    val singleChoice: Boolean = false)

data class NrPickerSpec(val title: String, val rows: List<NrPickerRow>, val query: TextFieldValue,
    val mode: NrPickerMode = NrPickerMode.Multiple, val apply: NrButtonSpec? = null,
    val searchLabel: String? = null, val summary: String? = null,
    val feedback: NrScreenFeedback = NrScreenFeedback.Ready)

data class NrPickerEvents(val onQuery: (TextFieldValue) -> Unit, val onToggle: (String) -> Unit,
    val onApply: () -> Unit, val onBack: () -> Unit)

private val accents = Regex("\\p{M}+")
private val punctuation = Regex("\\p{P}+")

internal fun String.foldSearchText(ignorePunctuation: Boolean = false): String {
    val plain = Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(accents, "")

    return if (ignorePunctuation) plain.replace(punctuation, "") else plain
}

internal fun NrPickerSpec.filteredRows(): List<NrPickerRow> {
    val term = query.text.trim().foldSearchText()

    return if (term.isEmpty()) rows else rows.filter { term in (it.label + " " +
        it.supporting.orEmpty()).trim().foldSearchText() }
}

@Composable
fun NrPickerScreen(picker: NrPickerSpec, events: NrPickerEvents, modifier: Modifier = Modifier,
    emptyContent: (@Composable (Modifier) -> Unit)? = null) =
    materialAppearance().NrPickerScreen(picker, events, modifier, emptyContent)

@Composable
fun NrAppearance.NrPickerScreen(picker: NrPickerSpec, events: NrPickerEvents, modifier: Modifier = Modifier,
    emptyContent: (@Composable (Modifier) -> Unit)? = null) {
    val appearance = this

    val rows = remember(picker.rows, picker.query.text) { picker.filteredRows() }
    BackHandler(onBack = events.onBack)

    NrScreen(NrFrame.Detail(NrTopBarSpec(picker.title, events.onBack)), picker.feedback.copy(appearance = appearance),
        modifier) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            appearance.NrSearchField(picker.query,
                NrSearchEvents(picker.searchLabel ?: stringResource(R.string.common_search), events.onQuery),
                Modifier.padding(NrLayout.rowPadding))
            if (rows.isEmpty() && emptyContent != null) emptyContent(Modifier.weight(1f))
            else PickerRows(rows, picker.mode, events.onToggle, Modifier.weight(1f))
            NrDivider()
            NrButton(picker.apply ?: NrButtonSpec(stringResource(R.string.common_apply)), events.onApply,
                Modifier.fillMaxWidth()
                .padding(NrLayout.rowPadding)
                .semantics { picker.summary?.let { stateDescription = it } }, owner = appearance)
        }
    }
}

@Composable
private fun PickerRows(rows: List<NrPickerRow>, mode: NrPickerMode, toggle: (String) -> Unit,
    modifier: Modifier = Modifier) {
    val groups = remember(rows) { rows.groupBy { it.section } }
    val group = if (mode == NrPickerMode.Single) Modifier.selectableGroup() else Modifier
    LazyColumn(modifier.fillMaxWidth().then(group)) {
        if (rows.isEmpty()) item {
            NrText(NrTextRole.Body, stringResource(R.string.kit_picker_no_results_empty), Modifier.padding(NrSpace.lg))
        }

        groups.forEach { (section, entries) -> pickerSection(section, entries, mode, toggle) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.pickerSection(section: String?, entries: List<NrPickerRow>, mode: NrPickerMode,
    toggle: (String) -> Unit) {
    if (section != null) stickyHeader(key = "section:$section") { NrStickySection(section) }

    items(entries, key = { "row:" + it.id }) { row ->
        PickerChoice(row, mode) { toggle(row.id) }
    }
}

@Composable
private fun PickerChoice(item: NrPickerRow, mode: NrPickerMode, toggle: () -> Unit) {
    val row = NrChoiceRow(item.label, item.supporting, item.enabled)
    val single = mode == NrPickerMode.Single || (mode == NrPickerMode.Mixed && item.singleChoice)

    if (single) NrRadioRow(row, item.state == ToggleableState.On, toggle) else NrCheckRow(row, item.state, toggle)
}
