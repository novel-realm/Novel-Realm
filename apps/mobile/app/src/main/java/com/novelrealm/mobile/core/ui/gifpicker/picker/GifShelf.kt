package com.novelrealm.mobile.feature.reader.gif.picker

import androidx.annotation.StringRes
import com.novelrealm.mobile.R

/**
 * A chip of the picker: the trending GIFs, the favourites, or a quick search. The quick searches send an English
 * [term], on which the provider finds more than on the French word the chip shows.
 */
enum class GifShelf(@StringRes val label: Int, val term: String = "") {
    TRENDING(R.string.reader_gif_trending_label),
    FAVORITES(R.string.reader_gif_favorites_label),
    LOL(R.string.reader_gif_lol_label, "lol"),
    SHOCKED(R.string.reader_gif_shocked_label, "shocked"),
    SAD(R.string.reader_gif_sad_label, "sad"),
    BRAVO(R.string.reader_gif_applause_label, "applause"),
    YES(R.string.reader_gif_yes_label, "yes"),
    NO(R.string.reader_gif_no_label, "no"),
}
