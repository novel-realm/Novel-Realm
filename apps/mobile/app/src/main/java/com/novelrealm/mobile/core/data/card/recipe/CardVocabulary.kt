package com.novelrealm.mobile.core.data.card.recipe

/** A word of a recipe, stored and sent by its [wire] name. An unknown name falls back to the default of its field. */
interface CardWord {
    val wire: String
}

/** How the picture is shown, or the ground drawn without one. */
enum class CardGround(override val wire: String) : CardWord {
    COVER("cover"), FADE("fade"), HALF("half"), ETCHING("etching"), MONOCHROME("monochrome"), BOOK("book"),
    PLAIN("plain"), GLOW("glow"), HORIZON("horizon");

    /** The picture covers the whole card. */
    val full: Boolean get() = this == COVER || this == MONOCHROME

    val pictured: Boolean get() = this != PLAIN && this != GLOW && this != HORIZON
}

enum class CardMatter(override val wire: String) : CardWord {
    SMOOTH("smooth"), PAPER("paper"), CLOTH("cloth"), RAIN("rain"), STARS("stars"), SNOW("snow");

    /** A surface, which a picture over the whole card would hide. */
    val surface: Boolean get() = this == PAPER || this == CLOTH
}

enum class CardFrame(override val wire: String) : CardWord {
    NONE("none"), LINE("line"), ENGRAVED("engraved"), MOUNT("mount")
}

enum class CardVoice(override val wire: String) : CardWord {
    ROMAN("roman"), TENDER("tender"), ELEGANT("elegant"), MODERN("modern"), POSTER("poster"), EPIC("epic"),
    SYSTEM("system"), HANDWRITTEN("handwritten")
}

/** [WIDE] sets each line as wide as the card, for the poster voice. */
enum class CardAlign(override val wire: String) : CardWord {
    LEFT("left"), CENTER("center"), RIGHT("right"), WIDE("wide")
}

enum class CardPlace(override val wire: String) : CardWord {
    AUTO("auto"), TOP("top"), MIDDLE("middle"), BOTTOM("bottom")
}

/** What stands around or behind the words. */
enum class CardDecor(override val wire: String) : CardWord {
    NONE("none"), PAGE("page"), DROP_CAP("drop-cap"), RULE("rule"), STRIPS("strips"), RELIC("relic"), GLASS("glass"),
    INK("ink");

    val window: Boolean get() = this == RELIC || this == GLASS || this == INK
}

enum class CardSignature(override val wire: String) : CardWord {
    LEFT("left"), CENTER("center"), ENDS("ends"), UNDER("under"), SEAL("seal"), NONE("none")
}

enum class CardGlow(override val wire: String) : CardWord {
    CORNER("corner"), FLOOR("floor")
}

/** [MARKER_AND_PEN] is what a style marks by itself; the other pens are those of the tool. */
enum class CardPen(override val wire: String) : CardWord {
    MARKER("marker"), PEN("pen"), CIRCLE("circle"), BRUSH("brush"), COLOR("color"), MARKER_AND_PEN("marker-and-pen");

    /** A line can sit over a colour without replacing it or changing the letters. */
    internal val line: Boolean get() = this == PEN || this == CIRCLE
}

internal const val CARD_WIDTH = 1080
private const val PORTRAIT_HEIGHT = 1350
private const val STORY_HEIGHT = 1920

/** [height] is that of a card 1080 wide, the unit of every measure of a recipe. */
enum class CardRatio(override val wire: String, val height: Int) : CardWord {
    PORTRAIT("4:5", PORTRAIT_HEIGHT), SQUARE("1:1", CARD_WIDTH), STORY("9:16", STORY_HEIGHT)
}

enum class PictureSource(override val wire: String) : CardWord {
    COVER("cover"), PHOTO("photo"), PAINTING("painting")
}
