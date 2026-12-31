package com.novelrealm.mobile.feature.card

import android.net.Uri
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.prints.styles.matchingStyle
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.card.picture.CardFace

/** What the screen is busy with: one thing at a time, so that two touches never do it twice. */
internal enum class CardTask(val keeps: Boolean = true) { OPEN(false), KEEP, DOWNLOAD }

/** What the middle button of a card offers. Nothing for a plain quote of someone else, which has no style. */
internal enum class CardMiddle { CUSTOMIZE, KEEP, KEPT }

internal data class CardUiState(
    val cards: List<ShownCard>,
    val index: Int = 0,
    val styles: List<SavedStyle> = emptyList(),
    val task: CardTask? = null,
    val novel: CommunityBook? = null,
    val notice: CardNotice? = null,
    val notices: Int = 0,
    val downloaded: Set<CardFace> = emptySet(),
    /** How many cards or styles were kept: each one is felt under the finger. */
    val done: Int = 0,
) {
    val current: ShownCard? get() = cards.getOrNull(index)

    val middle: CardMiddle? get() {
        val card = current ?: return null
        val recipe = card.source.print?.recipe

        return when {
            card.origin is CardOrigin.Quote && card.shareable -> CardMiddle.CUSTOMIZE
            card.author == null || recipe == null -> null
            recipe.matchingStyle(styles) != null -> CardMiddle.KEPT
            else -> CardMiddle.KEEP
        }
    }
}

internal data class CardNotice(val id: Int, val message: UiText)

internal sealed interface CardAction {
    data class Show(val index: Int) : CardAction
    data object OpenNovel : CardAction
    data object KeepStyle : CardAction

    /** [document] is the file chosen on Android 8 and 9 when the gallery is refused. */
    data class Download(val document: Uri? = null) : CardAction
    data object NovelOpened : CardAction
    data object NoticeShown : CardAction
}
