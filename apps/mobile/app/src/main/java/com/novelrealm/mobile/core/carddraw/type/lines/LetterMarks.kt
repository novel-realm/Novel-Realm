package com.novelrealm.mobile.core.carddraw.type.lines

import java.text.Normalizer

private val COMBINING = '\u0300'..'\u036F'
private val HANGING = '\u0323'..'\u0328'
private const val HORN = '\u031B'

/** What the capitals of a word carry: [above], the most accents one letter stacks, and marks [below] the line. */
internal class LetterMarks(text: String) {
    val above: Int
    val below: Boolean

    init {
        var stacked = 0
        var highest = 0
        var hanging = false

        for (letter in Normalizer.normalize(text, Normalizer.Form.NFD)) {
            when (letter) {
                in HANGING -> hanging = true
                HORN -> Unit
                in COMBINING -> stacked++
                else -> stacked = 0
            }

            highest = maxOf(highest, stacked)
        }

        above = highest
        below = hanging
    }
}
