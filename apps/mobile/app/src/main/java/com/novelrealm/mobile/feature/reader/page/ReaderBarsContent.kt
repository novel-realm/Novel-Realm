// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.reader.page

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.appbar.AppBarTitle
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.menu.NrMenuButton
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.slider.NrSeekBar
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.opening.openInBrowser
import com.novelrealm.mobile.core.ui.opening.sharePage
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import kotlinx.coroutines.delay

internal data class ReaderBarsContent(
    val title: String,
    val subtitle: String,
    val isFavorite: Boolean,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val surface: Color,
    val pageUrl: String? = null,
    val novelId: Long? = null,
)

private const val FULL_PERCENT = 100f

/** The share of the chapter read, from 0 to 1, with an unmeasured page counting as its top. */
fun percentFraction(percent: Int): Float = percent.coerceAtLeast(0) / FULL_PERCENT

@Composable
@ReadOnlyComposable
internal fun readerTopBarHeight() = with(LocalDensity.current) {
    val type = MaterialTheme.typography
    maxOf(NrSize.bar, type.titleLarge.lineHeight.toDp() + type.bodyMedium.lineHeight.toDp() + NrSpace.sm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrAppearance.ReaderTopBar(
    visible: Boolean,
    content: ReaderBarsContent,
    onAction: (ReaderAction) -> Unit,
) {
    val appearance = this

    val motion = appearance.motion
    val top = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    val openNovel = stringResource(R.string.common_open_novel)
    // The title leads to the page of its novel, as Mihon's.
    val novelLink = content.novelId?.let { id ->
        Modifier.clickable(onClickLabel = openNovel) { onAction(ReaderAction.OpenNovel(id)) }
    } ?: Modifier

    AnimatedVisibility(visible, enter = fadeIn(motion.effect()), exit = fadeOut(motion.effect())) {
        Column(Modifier.fillMaxWidth().drawBehind {
            drawRect(content.surface, Offset(0f, -top), Size(size.width, size.height + top))
        }) {
            AppBar(titleContent = { AppBarTitle(content.title, novelLink, content.subtitle) }, modifier =
                Modifier.height(readerTopBarHeight()), options = AppBarOptions(navigateUp = { onAction(
                ReaderAction.Back) }, windowInsets = WindowInsets(0), backgroundColor = content.surface, actions = {
                val bookmark = if (content.isFavorite) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder
                val label = stringResource(if (content.isFavorite) R.string.reader_bar_bookmark_remove_description
                    else R.string.reader_bar_bookmark_add_description)
                NrIconButton(NrIconButtonSpec(label, bookmark, checked = content.isFavorite),
                    { onAction(ReaderAction.ToggleFavorite) }, owner = appearance)
                NrIconButton(NrIconButtonSpec(stringResource(R.string.reader_bar_settings_description),
                    Icons.Outlined.Tune),
                    { onAction(ReaderAction.ToggleSettings) }, owner = appearance)
                ReaderOverflow(content.pageUrl, onAction)
            }))
        }
    }
}

/** External actions require the chapter page. Sending a message uses the community link instead. */
@Composable
private fun ReaderOverflow(pageUrl: String?, onAction: (ReaderAction) -> Unit) {
    val context = LocalContext.current
    val items = listOfNotNull(
        pageUrl?.let { url ->
            NrMenuItemSpec(stringResource(R.string.reader_site_open_webview_label), {
                onAction(ReaderAction.OpenWebView(url))
            })
        },
        pageUrl?.let { url ->
            NrMenuItemSpec(stringResource(R.string.webview_open_in_browser_label), { context.openInBrowser(url) })
        },
        pageUrl?.let { url ->
            NrMenuItemSpec(stringResource(R.string.common_share), { context.sharePage(url) })
        },
        NrMenuItemSpec(stringResource(R.string.reader_bar_send_message_description), { onAction(ReaderAction.SendTo) }),
    )

    NrMenuButton(items, label = stringResource(R.string.reader_bar_more_options_description))
}

/**
 * A slider between the chapter arrows, the percentage under it: the bar of the reader before the redesign. The percent
 * is read inside the bar, so that a scroll recomposes the slider alone, and nothing while the bar is hidden.
 */
@Composable
internal fun NrAppearance.ReaderBottomBar(
    visible: Boolean,
    content: ReaderBarsContent,
    percent: () -> Int,
    onAction: (ReaderAction) -> Unit,
) {
    val appearance = this

    val motion = appearance.motion
    val bottom = WindowInsets.navigationBars.getBottom(LocalDensity.current).toFloat()
    val progressDescription = stringResource(R.string.reader_bar_progress_description)

    AnimatedVisibility(
        visible,
        enter = fadeIn(motion.effect()) + slideInVertically(motion.effect()) { it },
        exit = fadeOut(motion.effect()) + slideOutVertically(motion.effect()) { it },
    ) {
        Column(Modifier.fillMaxWidth().drawBehind {
            drawRect(content.surface, size = Size(size.width, size.height + bottom))
        }.padding(horizontal = NrSpace.sm, vertical = NrSpace.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                appearance.ChapterArrow(next = false, enabled =
                    content.hasPrevious) { onAction(ReaderAction.OpenPrevious) }
                // The position stays the reader's: a drag seeks, and the slider shows where the reader lands.
                NrSeekBar(progressDescription, percentFraction(percent()), { onAction(ReaderAction.Seek(it)) },
                    Modifier.weight(1f))
                appearance.ChapterArrow(next = true, enabled = content.hasNext) { onAction(ReaderAction.OpenNext) }
            }

            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                NrText(NrTextRole.Meta, stringResource(R.string.reader_progress_percent_label,
                    percent().coerceAtLeast(0)), Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun NrAppearance.ChapterArrow(next: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val icon = if (next) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft
    val label = stringResource(if (next) R.string.reader_chapter_next_label else R.string.reader_chapter_previous_label)

    NrIconButton(NrIconButtonSpec(label, icon, state = availability(enabled)), onClick, owner = this@ChapterArrow)
}

private fun availability(enabled: Boolean) = if (enabled) NrButtonStatus.Ready else NrButtonStatus.Disabled

@Composable
internal fun NrAppearance.ReaderBackBar(background: Color, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = readerTopBarHeight()).background(background)
        .padding(horizontal = NrSpace.xs), contentAlignment = Alignment.CenterStart) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_back),
            Icons.AutoMirrored.Filled.ArrowBack), onBack, owner =
            this@ReaderBackBar)
    }
}

private const val SKELETON_DELAY_MILLIS = 150L

@Composable
internal fun ReaderLoading(owner: NrAppearance = materialAppearance()) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SKELETON_DELAY_MILLIS)
        visible = true
    }

    if (visible) NrSkeleton(NrSkeletonPattern.Text, Modifier.safeDrawingPadding().padding(top = readerTopBarHeight()),
        owner = owner)
}

/**
 * Mihon's loading card while a neighbour loads, over the chapter and its bars, which take no touch meanwhile. It is
 * drawn in the reader's own window, and only from [SKELETON_DELAY_MILLIS] on, as the reader's skeleton: a neighbour
 * read from the disk or already fetched opens with no card at all.
 */
@Composable
internal fun NrAppearance.ReaderAdjacentLoading(modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SKELETON_DELAY_MILLIS)
        visible = true
    }

    Box(modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } },
        contentAlignment = Alignment.Center) {
        if (visible) {
            Box(Modifier.matchParentSize().background(colors.scrim))
            NrSurface(NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.hero, NrElevation.modal)) {
                Row(Modifier.padding(NrSpace.xxl), horizontalArrangement = Arrangement.spacedBy(NrSpace.lg),
                    verticalAlignment = Alignment.CenterVertically) {
                    NrProgress(decorative = true, owner = this@ReaderAdjacentLoading)
                    NrText(NrTextRole.Body, stringResource(R.string.reader_bar_loading_label))
                }
            }
        }
    }
}

@Composable
internal fun NrAppearance.ReaderEmptyFooter(hasNext: Boolean, onNext: () -> Unit) {
    if (hasNext) NrButton(NrButtonSpec(stringResource(R.string.reader_chapter_next_label)), onNext,
        Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.sm), owner = this@ReaderEmptyFooter)
}
