package com.novelrealm.mobile.feature.profile.pinning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.excerpt.onRunningLines
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.bookcard.displayNumber
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.core.ui.novel.chapterReference
import com.novelrealm.mobile.feature.profile.overview.accountFeedback

private const val QUOTE_LINES = 6
private val TILE_MIN = NrSocialGeometry.pinnedQuoteTile

@Composable
fun PinnedQuoteScreen(navigation: PinnedQuoteNavigation, modifier: Modifier = Modifier,
    viewModel: PinnedQuoteViewModel = viewModel(factory = PinnedQuoteViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MoveWhenResumed(state.done) { navigation.onBack() }

    val quotes = state.quotes
    val feedback = when {
        quotes != null && quotes.isEmpty() -> NrScreenFeedback(NrPhase.Empty(NrMessage(
            stringResource(R.string.profile_pinned_quote_empty_title),
            stringResource(R.string.profile_pinned_quote_empty_help))))
        else -> accountFeedback(state.error, quotes != null) { viewModel.onAction(PinnedQuoteAction.Load) }
    }

    NrScreen(
        NrFrame.Detail(NrTopBarSpec(stringResource(R.string.profile_pinned_quote_title), navigation.onBack)),
        feedback, modifier,
    ) { padding ->
        LazyVerticalGrid(GridCells.Adaptive(TILE_MIN), Modifier.fillMaxSize(), contentPadding = PaddingValues(
            start = NrSpace.lg, top = padding.calculateTopPadding() + NrSpace.sm, end = NrSpace.lg,
            bottom = padding.calculateBottomPadding() + NrSpace.lg),
            verticalArrangement = Arrangement.spacedBy(NrSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            item(key = "none") {
                NoneTile(state.pinned == null, !state.busy) { viewModel.onAction(PinnedQuoteAction.Choose(null)) }
            }

            items(quotes.orEmpty(), key = { it.id }) { quote ->
                QuoteTile(quote, state.pinned == quote.id, !state.busy) {
                    viewModel.onAction(PinnedQuoteAction.Choose(quote.id))
                }
            }
        }
    }
}

@Composable
private fun NoneTile(chosen: Boolean, enabled: Boolean, choose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.tile(chosen, enabled, choose).background(scheme.surfaceContainer), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(
            NrSpace.sm)) {
            NrIcon(NrIconSpec(Icons.Outlined.DoNotDisturbOn, null))
            NrText(NrTextRole.Label, stringResource(R.string.profile_pinned_quote_none_label))
        }

        if (chosen) ChosenMark()
    }
}

@Composable
private fun QuoteTile(quote: SocialPostResponse, chosen: Boolean, enabled: Boolean, choose: () -> Unit) {
    val colors = materialColors()
    val chapter = quote.book?.displayNumber?.let {
        " · ${chapterReference("", it).resolve()}"
    }.orEmpty()

    Box(Modifier.tile(chosen, enabled, choose).background(colors.surfaceRaised)) {
        AsyncImage(resolveImageUrl(quote.book?.coverImageUrl), null, Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.scrim, colors.overlay))))
        CompositionLocalProvider(LocalContentColor provides colors.onMedia) {
            Column(Modifier.fillMaxSize().padding(NrSpace.md), verticalArrangement = Arrangement.SpaceBetween) {
                NrText(NrTextRole.Secondary,
                    stringResource(R.string.profile_quote_text, quote.content?.quotedText.orEmpty().onRunningLines()),
                    options = NrTextOptions(maxLines = QUOTE_LINES, overflow = TextOverflow.Ellipsis))
                NrText(NrTextRole.Meta, stringResource(R.string.profile_pinned_quote_book_label,
                    quote.book?.title.orEmpty(), chapter),
                    options = NrTextOptions(maxLines = 2, overflow = TextOverflow.Ellipsis))
            }
        }

        if (chosen) ChosenMark()
    }
}

@Composable
@ReadOnlyComposable
private fun Modifier.tile(chosen: Boolean, enabled: Boolean, choose: () -> Unit): Modifier {
    val ring = if (chosen) Modifier.border(NrLayout.focusStroke, MaterialTheme.colorScheme.primary, NrShape.medium)
        else Modifier

    return aspectRatio(NrSocialGeometry.QUOTE_RATIO).clip(NrShape.medium).then(ring)
        .selectable(chosen, enabled, Role.RadioButton, onClick = choose)
}

@Composable
private fun ChosenMark() {
    Box(Modifier.fillMaxSize().padding(NrSpace.sm), Alignment.TopEnd) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
            NrIcon(NrIconSpec(Icons.Outlined.CheckCircle, stringResource(R.string.profile_quote_pinned_label)))
        }
    }
}
