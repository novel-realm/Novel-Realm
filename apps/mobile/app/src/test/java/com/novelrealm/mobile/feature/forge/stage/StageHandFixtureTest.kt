package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.view.ForgeView

internal open class StageHandFixtureTest {
    protected val sentence = "Le monde se tait."
    protected val acts = mutableListOf<ForgeAction>()
    protected val felt = mutableListOf<String>()
    protected var card = pressedCard(sentence, CardRecipe(CardLook(ground = CardGround.PLAIN)))
    protected var view = ForgeView()
    protected var onHandle = false
    protected val hand = StageHand({ StageScene(card, Rect(0f, 0f, 1080f, 1350f), view) }, ::act, object : StageFeel {
        override fun held() = felt.plusAssign("held")

        override fun centred() = felt.plusAssign("centred")

        override fun onHandle(box: Rect, point: Offset): Boolean = onHandle
    })

    protected fun touch(point: Offset) {
        hand.press(point)
        hand.lift()
    }

    private fun act(action: ForgeAction) {
        acts += action

        if (action is ForgeAction.Show) view = action.view
    }

    protected fun edits() = acts.filterIsInstance<ForgeAction.Edit>().map { it.edit }

    protected fun previews() = acts.filterIsInstance<ForgeAction.Preview>()

    protected fun word(place: Int): Offset = card.sheet.words[place].box.centre

    protected fun range(first: Int, last: Int) =
        CardRange(card.sheet.words[first].range.start, card.sheet.words[last].range.end)

    private val CardBox.centre: Offset get() = Offset((left + right) / 2, (top + bottom) / 2)
}
