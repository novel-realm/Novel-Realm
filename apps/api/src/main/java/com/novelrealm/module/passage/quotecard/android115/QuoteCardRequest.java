package com.novelrealm.module.passage.quotecard.android115;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * A quote card as La Forge saves it: the look, the ratio, the picture and its framing, the signature lines, the passage
 * kept, the rewrite, the underlined words and the blocks a finger moved. Ranges count UTF-16 units, as on the device.
 * The photo a card may draw on is not here: it travels as a file, and the device's own name for it never leaves it.
 * The contract keeps the name of the design, which the response carries back.
 */
@Schema(name = "QuoteCardDesign")
public record QuoteCardRequest(
        @Min(value = 1, message = "{QUOTE_CARD_UNKNOWN_SCHEMA}") @Max(value = SCHEMA, message = "{QUOTE_CARD_UNKNOWN_SCHEMA}") int schema,
        @NotNull(message = "{QUOTE_CARD_UNKNOWN_LOOK}") @Valid CardLook look,
        @NotNull(message = "{QUOTE_CARD_UNKNOWN_RATIO}") CardRatio ratio,
        @NotNull(message = "{QUOTE_CARD_INVALID_PICTURE}") @Valid CardPicture picture,
        @NotNull(message = "{QUOTE_CARD_INVALID_CARD}") CardSignature signature,
        @Nullable @Valid CardRange kept,
        @Nullable @Size(max = MAX_REWRITE_UNITS, message = "{QUOTE_CARD_LONG_REWRITE}") String rewrite,
        @Nullable @Size(max = MAX_MARKS, message = "{QUOTE_CARD_TOO_MANY_MARKS}")
        List<@NotNull(message = "{QUOTE_CARD_TOO_MANY_MARKS}") @Valid CardRange> marks,
        @Nullable @Size(max = MAX_LAYERS, message = "{QUOTE_CARD_INVALID_LAYOUT}")
        List<@NotNull(message = "{QUOTE_CARD_INVALID_LAYOUT}") @Valid CardLayerPlacement> layout) {

    public static final int SCHEMA = 2;
    static final int MAX_REWRITE_UNITS = 2000;
    static final int MAX_REWRITE_GRAPHEMES = 500;
    static final int MAX_MARKS = 3;
    static final int MAX_LAYERS = 5;

    public QuoteCardRequest {
        marks = marks == null ? List.of() : marks;
        layout = layout == null ? List.of() : layout;
    }

    /** The template, the tint, and the type overrides, null meaning « as the template says ». */
    public record CardLook(@NotNull(message = "{QUOTE_CARD_UNKNOWN_LOOK}") CardTemplate template,
            @NotNull(message = "{QUOTE_CARD_UNKNOWN_LOOK}") CardTint tint, @Nullable CardFamily family, @Nullable Boolean italic,
            @Nullable CardAlign align) {}

    /** The picture of the card and its framing: a focus from 0 to 1 on each axis, null for the template's own. */
    public record CardPicture(@NotNull(message = "{QUOTE_CARD_INVALID_PICTURE}") CardPictureSource source,
            @Nullable @DecimalMin(value = "0", message = "{QUOTE_CARD_INVALID_PICTURE}")
            @DecimalMax(value = "1", message = "{QUOTE_CARD_INVALID_PICTURE}") Float focusX,
            @Nullable @DecimalMin(value = "0", message = "{QUOTE_CARD_INVALID_PICTURE}")
            @DecimalMax(value = "1", message = "{QUOTE_CARD_INVALID_PICTURE}") Float focusY,
            @DecimalMin(value = "1", message = "{QUOTE_CARD_INVALID_PICTURE}") @DecimalMax(value = "1.8", message = "{QUOTE_CARD_INVALID_PICTURE}")
            float zoom) {}

    /** The lines printed under the quote: the chapter's title, the novel's author, the reader who chose it. */
    public record CardSignature(boolean chapterTitle, boolean author, boolean reader) {}

    public record CardRange(int start, int end) {}

    /**
     * Where a moved block stands: its centre as a share of the safe area, its scale over the template's size, or its
     * height as a share of the safe area once the ratio changed.
     */
    public record CardLayerPlacement(@NotNull(message = "{QUOTE_CARD_INVALID_LAYOUT}") CardLayer layer,
            @DecimalMin(value = "0", message = "{QUOTE_CARD_INVALID_LAYOUT}")
            @DecimalMax(value = "1", message = "{QUOTE_CARD_INVALID_LAYOUT}") float x,
            @DecimalMin(value = "0", message = "{QUOTE_CARD_INVALID_LAYOUT}")
            @DecimalMax(value = "1", message = "{QUOTE_CARD_INVALID_LAYOUT}") float y,
            @DecimalMin(value = "0.5", message = "{QUOTE_CARD_INVALID_LAYOUT}") @DecimalMax(value = "2.5", message = "{QUOTE_CARD_INVALID_LAYOUT}")
            float scale,
            @Nullable @DecimalMin(value = "0", inclusive = false, message = "{QUOTE_CARD_INVALID_LAYOUT}")
            @DecimalMax(value = "1", message = "{QUOTE_CARD_INVALID_LAYOUT}") Float height) {}

    public enum CardTemplate { VOILE, FENETRE, LUEUR, CONTREJOUR, PAGE }

    public enum CardTint { AUTO, PAPER, NIGHT, PALETTE_1, PALETTE_2, PALETTE_3 }

    public enum CardFamily { SERIF, SANS }

    public enum CardAlign { START, CENTER, END }

    public enum CardRatio { PORTRAIT, STORY, SQUARE }

    public enum CardPictureSource { COVER, PHOTO }

    public enum CardLayer { BODY, TITLE, CHAPTER, AUTHOR, READER }
}
