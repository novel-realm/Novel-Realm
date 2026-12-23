package com.novelrealm.mobile.feature.reader.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.chapter.breakableHeading
import com.novelrealm.mobile.feature.reader.chapter.communityNotice
import com.novelrealm.mobile.feature.reader.chapter.displayTitle
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsPanel
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterDiscussion
import com.novelrealm.mobile.feature.reader.passage.text.OrphanedCommentsPanel
import com.novelrealm.mobile.feature.reader.passage.text.readingMinutes

/** A short gradient stroke parts the title from the text, without the stiffness of a full-width divider. */
@Composable
internal fun NrAppearance.ChapterHeading(
    chapter: ChapterText,
    wordCount: Int,
    foreground: Color,
) {
    val colors = this.colors
    val title = breakableHeading(chapter.displayTitle.resolve())

    // As in Mihon, the name of the chapter alone: its number shows only where the chapter has no name.
    Column {
        BasicText(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = foreground),
        )

        Spacer(Modifier.height(NrSpace.md + NrSpace.hair))
        Box(
            modifier = Modifier
                .width(NrSize.twoLineRow)
                .height(NrSpace.hair)
                .clip(NrShape.pill)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            colors.accentFill,
                            colors.accentFill.copy(alpha = 0f),
                        ),
                    ),
                ),
        )

        if (wordCount > 0) {
            Spacer(Modifier.height(NrSpace.md))
            CompositionLocalProvider(LocalContentColor provides foreground.copy(alpha = 0.74f)) {
                NrText(NrTextRole.Meta, pluralStringResource(R.plurals.reader_chapter_reading_time,
                    readingMinutes(wordCount), readingMinutes(wordCount)))
            }
        }
    }
}

@Composable
internal fun ColumnScope.ChapterEndSection(
    content: ChapterPageContent,
    screen: ReaderScreenState,
    onAction: (ReaderAction) -> Unit,
) {
    val inset = (NrSpace.lg - content.display.style.horizontalPadding).coerceAtLeast(NrSpace.none)

    NrDivider(Modifier.fillMaxWidth())
    Spacer(Modifier.height(NrSpace.xl))
    ChapterNavigation(content, onAction, Modifier.padding(horizontal = inset), owner = content.display.style.appearance)
    Spacer(Modifier.height(NrSpace.xxl))

    if (content.display.community != Community.READY) {
        CommunityWaiting(content.display, { onAction(ReaderAction.RetryCommunity) },
            Modifier.padding(horizontal = inset))

        return
    }

    OrphanedCommentsPanel(screen.chapterId, content.display.style.foreground, Modifier.padding(horizontal = inset))
    Box(Modifier.fillMaxWidth().padding(horizontal = inset).onPlaced {
        screen.discussionTop = it.positionInParent().y.toInt()
    }) {
        val revealed = screen.focus.discussionComment
        ChapterCommentsPanel(ChapterDiscussion(screen.chapterId, revealed), content.display.style,
            onOpenUser = { onAction(ReaderAction.OpenUser(it)) })
    }
}

/**
 * In place of the discussion of a chapter the server does not know yet: its skeleton while the server learns of it,
 * a line once the server will not know it, which [onRetry] asks again when the server may. The comments are asked for
 * once the chapter has its id.
 */
@Composable
private fun CommunityWaiting(display: PageDisplay, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (display.community == Community.CONNECTING) {
        NrSkeleton(NrSkeletonPattern.Row, modifier.fillMaxWidth(), owner = display.style.appearance)

        return
    }

    val off = display.community == Community.OFF
    val line = if (off) stringResource(R.string.reader_community_off_message)
        else communityNotice(display.community).resolve()

    Column(modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalContentColor provides display.style.foreground.copy(alpha = 0.74f)) {
            NrText(NrTextRole.Meta, line)
        }

        if (!off) {
            NrButton(NrButtonSpec(stringResource(R.string.common_retry), NrButtonKind.Text), onRetry,
                owner = display.style.appearance)
        }
    }
}
