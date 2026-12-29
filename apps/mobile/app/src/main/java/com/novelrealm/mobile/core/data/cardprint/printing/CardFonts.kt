package com.novelrealm.mobile.core.data.cardprint.printing

import android.content.res.AssetManager
import android.graphics.Typeface

internal class CardFonts(private val assets: AssetManager) {
    private val cache = mutableMapOf<Triple<String, Int, Boolean>, Typeface>()

    fun face(family: String, weight: Int, italic: Boolean): Typeface = cache.getOrPut(Triple(family, weight, italic)) {
        if (family == "figtree") {
            val name = if (italic) "Figtree-Italic" else "Figtree"
            Typeface.Builder(assets, "quote-cards/fonts/figtree/$name.ttf")
                .setFontVariationSettings("'wght' $weight")
                .setFallback("sans-serif")
                .build()
        } else {
            Typeface.Builder(assets, spectralAsset(weight, italic))
                .setFallback("serif")
                .build()
        }
    }
}

internal fun spectralAsset(weight: Int, italic: Boolean): String {
    val filename = when {
        weight >= 500 && italic -> "MediumItalic"
        weight >= 500 -> "Medium"
        italic -> "Italic"
        else -> "Regular"
    }

    return "quote-cards/fonts/spectral/Spectral-$filename.ttf"
}
