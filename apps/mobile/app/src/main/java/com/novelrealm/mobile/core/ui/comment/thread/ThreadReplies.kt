package com.novelrealm.mobile.core.ui.comment.thread

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.comment.actions.ActionHeight
import com.novelrealm.mobile.core.ui.comment.message.CommentAppearance
import com.novelrealm.mobile.core.ui.comment.message.rememberVeil

private const val FIRST_PAGE = 5
private const val NEXT_PAGE = 10
private const val CHEVRON_EXPANDED_DEGREES = 180f
private const val CHEVRON_COLLAPSED_DEGREES = 0f

private val ElbowRadius = NrSocialGeometry.replyInset
private val ToggleElbowY = ActionHeight / 2

/**
 * How many replies of a thread are unfolded, and what the toggle under them says: the first [FIRST_PAGE], then
 * [NEXT_PAGE] more at a time as TikTok pages them, then the toggle folds them all again.
 */
internal data class ReplyPaging(val total: Int, val shown: Int) {
    val complete: Boolean get() = shown >= total

    val label: UiText
        get() = when {
            complete -> UiText.Resource(R.string.ui_thread_hide_label)
            shown == 0 -> UiText.Plural(R.plurals.ui_thread_show_count, total)
            else -> UiText.Plural(R.plurals.ui_thread_more_count, total - shown)
        }

    fun next(): Int = when {
        complete -> 0
        shown == 0 -> minOf(FIRST_PAGE, total)
        else -> minOf(shown + NEXT_PAGE, total)
    }
}

/**
 * The replies of a root, one level as on YouTube and TikTok, folded behind a toggle and hung from the root's avatar by
 * a rail. The discussion says how many are unfolded.
 */
@Composable
internal fun NrAppearance.ThreadReplies(
    root: ThreadComment,
    actions: CommentThreadActions,
    geometry: ThreadGeometry,
) {
    val appearance = this

    val avatar = geometry.look.replyAvatar
    val elbow = RowTopPadding + avatar / 2
    val shown = actions.replyCounts[root.id] ?: 0
    val paging = ReplyPaging(root.replies.size, shown.coerceAtMost(root.replies.size))
    val reducedMotion = rememberReducedMotion(owner = appearance)

    Column {
        Column(
            modifier = Modifier
                .then(if (reducedMotion) Modifier else Modifier.animateContentSize(appearance.motion.effect()))
                .padding(start = geometry.textColumn, end = geometry.contentInset),
        ) {
            root.replies.take(paging.shown).forEachIndexed { index, reply ->
                val last = index == paging.shown - 1 && paging.complete

                Box(modifier = Modifier.railElbow(geometry, elbow, last)) {
                    appearance.ThreadRow(
                        comment = reply,
                        replyTo = replyTargetOf(reply, root),
                        appearance = CommentAppearance(geometry.look, avatar, contentInset = NrSpace.none,
                            editor = geometry.editor, veil = reply.rememberVeil()),
                        actions = actions.boundTo(reply, root),
                    )
                }
            }
        }

        RepliesToggle(
            paging = paging,
            weight = geometry.look.toggleWeight,
            onToggle = { actions.onShowReplies(root.id, paging.next()) },
            modifier = Modifier
                .padding(start = geometry.textColumn, bottom = geometry.look.rowEnd)
                .then(if (paging.complete) Modifier else Modifier.railElbow(geometry, ToggleElbowY, last = true)),
        )
    }
}

/** One path with square ends: the rail is translucent, and two strokes that overlap would leave a lighter dot. */
private fun Modifier.railElbow(geometry: ThreadGeometry, elbowY: Dp, last: Boolean): Modifier = drawBehind {
    val x = (geometry.railX - geometry.textColumn).toPx()
    val y = elbowY.toPx()
    val radius = ElbowRadius.toPx()
    val rail = Path().apply {
        moveTo(x, 0f)
        lineTo(x, y - radius)
        quadraticTo(x, y, x + radius, y)
        lineTo(-RailGap.toPx(), y)

        if (!last) {
            moveTo(x, y - radius)
            lineTo(x, size.height)
        }
    }

    drawPath(rail, color = geometry.look.railColor, style = Stroke(geometry.look.railStroke.toPx()))
}

@Composable
private fun RepliesToggle(paging: ReplyPaging, weight: FontWeight, onToggle: () -> Unit,
    modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val chevronRotation by animateFloatAsState(
        targetValue = if (paging.complete) CHEVRON_EXPANDED_DEGREES else CHEVRON_COLLAPSED_DEGREES,
        animationSpec = platformMotion().effect(),
        label = "repliesChevron",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .compactTouchTarget(ActionHeight)
            .clip(NrShape.pill)
            .clickable(onClick = onToggle)
            .padding(end = NrSpace.md),
    ) {
        NrText(NrTextRole.Label, paging.label.resolve(),
            options = NrTextOptions(fontWeight = weight, color = accent))

        Spacer(Modifier.width(NrSpace.hair))
        NrIcon(NrIconSpec(Icons.Filled.KeyboardArrowDown, null), Modifier
                .size(NrSize.iconCompact)
                .rotate(chevronRotation), tint = accent)
    }
}
