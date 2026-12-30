package com.novelrealm.mobile.core.carddraw.press

import com.novelrealm.mobile.core.carddraw.composition.layout.BodyLayout
import com.novelrealm.mobile.core.carddraw.composition.layout.CardJob
import com.novelrealm.mobile.core.carddraw.composition.layout.CardRoom
import com.novelrealm.mobile.core.carddraw.composition.light.LetterInk
import com.novelrealm.mobile.core.carddraw.composition.light.LightMap
import com.novelrealm.mobile.core.carddraw.composition.light.Veil
import com.novelrealm.mobile.core.carddraw.composition.light.settled
import com.novelrealm.mobile.core.carddraw.composition.words.LetterLayer
import com.novelrealm.mobile.core.carddraw.ground.GroundLayer
import com.novelrealm.mobile.core.carddraw.ground.finish
import com.novelrealm.mobile.core.carddraw.ground.matter
import com.novelrealm.mobile.core.carddraw.type.setting.BodyMeasure
import com.novelrealm.mobile.core.carddraw.type.setting.Passage
import com.novelrealm.mobile.core.carddraw.type.signature.handwriting
import com.novelrealm.mobile.core.carddraw.type.signature.signature
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe

enum class CardMode { FULL, TILE, PHRASE, GROUND }

object CardPress {
    const val WIDTH = 1080f

    private fun CardPart.includes(part: CardPart) = this == CardPart.WHOLE || this == part

    fun compose(
        recipe: CardRecipe,
        subject: CardSubject,
        pictures: CardPictures,
        mode: CardMode = CardMode.FULL,
    ): CardSheet {
        val job = CardJob(recipe, subject, pictures, mode)
        val room = CardRoom(job)
        val body = BodyMeasure(room, Passage(job))
        val text = BodyLayout(room, body).arrange()
        val ground = GroundLayer(room, text)

        return LightMap(ground).use { light ->
            val ink = LetterInk(ground, light)
            val shades = Veil(ink).resolve(light)
            val colors = ink.settled(light)
            val letters = LetterLayer(ink, body)

            val signature = ink.signature(body.face.voice, light)
            val note = ink.handwriting(light, letters.marks.last, signature?.occupied)

            CardSheet(text, signature?.box, colors, room.place) { canvas, part ->
                if (part.includes(CardPart.GROUND)) {
                    ground.draw(canvas)
                    ground.matter(canvas)
                    shades.forEach { it.draw(canvas) }
                    ground.finish(canvas, colors.frame)
                }

                if (part.includes(CardPart.WORDS)) letters.draw(canvas)

                if (part.includes(CardPart.SIGNATURE)) signature?.draw(canvas, part == CardPart.WHOLE)

                if (part.includes(CardPart.WORDS)) note?.draw(canvas)
            }
        }
    }
}
