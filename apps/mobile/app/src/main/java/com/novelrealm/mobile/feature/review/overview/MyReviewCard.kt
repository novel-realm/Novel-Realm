package com.novelrealm.mobile.feature.review.overview

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerStyle
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.review.rating.RatingBar

internal const val REVIEW_LENGTH = 2_000

@Composable
internal fun MyReviewCard(page: ReviewsUiState, onAction: (ReviewsAction) -> Unit, modifier: Modifier = Modifier) {
    val field = rememberDraftFieldState(page.myBody)
    val rate: (Int) -> Unit = { onAction(ReviewsAction.Rate(it)) }

    val lengthError = pluralStringResource(R.plurals.review_editor_length_error, REVIEW_LENGTH, REVIEW_LENGTH)
        .takeIf { field.value.text.trim().length > REVIEW_LENGTH }
    Column(modifier.padding(NrSpace.lg), verticalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
        Column {
            NrText(NrTextRole.Section, stringResource(R.string.review_editor_rating_title))
            RatingBar(page.myRating, onRate = rate.takeIf { page.writable })
        }

        NrTextField(NrFieldModel(field.value, stringResource(R.string.review_editor_comment_hint),
            NrFieldKind.Multiline, error = lengthError,
            enabled = !page.busy, readOnly = page.draftConflict, clearable = false), NrFieldEvents({
            field.edit(it)?.let { text -> onAction(ReviewsAction.ChangeBody(text)) }
        }))

        if (!page.draftConflict) {
            NrSpoilerToggle(page.mySpoiler, style = NrSpoilerStyle.Labelled) { onAction(ReviewsAction.ToggleSpoiler) }
        }

        ReviewEditorActions(page, onAction)
    }
}

@Composable
private fun ReviewEditorError(page: ReviewsUiState) {
    val error = if (page.draftConflict) page.error?.resolve() ?: stringResource(R.string.review_editor_conflict)
        else page.formError?.resolve()

    if (error != null) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.error) {
            NrText(NrTextRole.Secondary, error, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun ReviewEditorActions(page: ReviewsUiState, onAction: (ReviewsAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
        ReviewEditorError(page)

        if (page.draftConflict) {
            NrButton(NrButtonSpec(stringResource(R.string.review_editor_reload_label)),
                { onAction(ReviewsAction.ReloadCurrent) }, Modifier.fillMaxWidth())
        } else {
            NrButton(NrButtonSpec(stringResource(R.string.review_editor_save_label), state = page.submitStatus()),
                { onAction(ReviewsAction.Save) }, Modifier.fillMaxWidth())
            if (page.myReview != null) NrButton(NrButtonSpec(stringResource(R.string.review_editor_delete_label),
                NrButtonKind.Text, page.deleteStatus()), { onAction(ReviewsAction.Delete) }, Modifier.fillMaxWidth())
        }
    }
}

private fun ReviewsUiState.submitStatus() = when {
    isSaving -> NrButtonStatus.Loading
    canSave -> NrButtonStatus.Ready
    else -> NrButtonStatus.Disabled
}

private fun ReviewsUiState.deleteStatus() = if (canDelete) NrButtonStatus.Ready else NrButtonStatus.Disabled
