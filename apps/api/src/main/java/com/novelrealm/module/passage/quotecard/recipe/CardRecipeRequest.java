package com.novelrealm.module.passage.quotecard.recipe;

import static com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest.INVALID;
import static com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest.MAX_NAME;
import static com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest.SCHEMA;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** The names of tools and colours travel as strings so that two phones can know different vocabularies. */
@Schema(name = "CardRecipe")
public record CardRecipeRequest(
        @Valid @NotNull(message = INVALID) CardRecipeLookRequest look,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String ratio,
        @Valid @NotNull(message = INVALID) CardRecipePicture picture,
        @Valid @NotNull(message = INVALID) CardText words,
        @Valid @NotNull(message = INVALID) CardCredits credits,
        @Valid @NotNull(message = INVALID) CardMoves moved,
        @Min(value = SCHEMA, message = INVALID) @Max(value = SCHEMA, message = INVALID) int schema) {

    static final int SCHEMA = 3;
    static final int MAX_NAME = 64;
    static final int PERCENT = 100;
    public static final int WIDTH = 1080;
    public static final int STORY_HEIGHT = 1920;
    private static final int MAX_TEXT = 500;
    private static final int MAX_MARKS = 40;
    private static final int MAX_NOTE = 40;
    private static final int MAX_ZOOM = 80;
    static final String INVALID = "{QUOTE_CARD_INVALID_CARD}";

    public record CardRecipePicture(
            @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String source,
            @Nullable @Size(max = MAX_NAME, message = INVALID) String painting,
            @Nullable @Min(value = 0, message = INVALID) @Max(value = PERCENT, message = INVALID) Integer panX,
            @Nullable @Min(value = 0, message = INVALID) @Max(value = PERCENT, message = INVALID) Integer panY,
            @Min(value = 0, message = INVALID) @Max(value = MAX_ZOOM, message = INVALID) int zoom) {}

    public record CardText(@Nullable @Valid CardRecipeRange kept,
            @Nullable @Size(max = MAX_TEXT, message = "{QUOTE_CARD_LONG_REWRITE}") String rewrite,
            @NotNull(message = INVALID) @Size(max = MAX_MARKS, message = INVALID)
            List<@NotNull(message = INVALID) @Valid CardMark> marks, boolean unmarked) {}

    public record CardRecipeRange(
            @Min(value = 0, message = INVALID) @Max(value = MAX_TEXT - 1, message = INVALID) int start,
            @Min(value = 1, message = INVALID) @Max(value = MAX_TEXT, message = INVALID) int end) {}

    public record CardMark(
            @Min(value = 0, message = INVALID) @Max(value = MAX_TEXT - 1, message = INVALID) int start,
            @Min(value = 1, message = INVALID) @Max(value = MAX_TEXT, message = INVALID) int end,
            @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String pen) {}

    public record CardCredits(boolean title, boolean chapter, boolean author, boolean reader,
            @NotNull(message = INVALID) @Size(max = MAX_NOTE, message = INVALID) String note,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(defaultValue = "false") @Nullable Boolean chapterTitle) {
        public CardCredits {
            // Omitting the default preserves fingerprints of recipes saved before title support.
            chapterTitle = Boolean.TRUE.equals(chapterTitle) ? true : null;
        }
    }

    public record CardMoves(
            @Min(value = -WIDTH, message = INVALID) @Max(value = WIDTH, message = INVALID) int textX,
            @Min(value = -STORY_HEIGHT, message = INVALID) @Max(value = STORY_HEIGHT, message = INVALID) int textY,
            @Min(value = -WIDTH, message = INVALID) @Max(value = WIDTH, message = INVALID) int creditX,
            @Min(value = -STORY_HEIGHT, message = INVALID) @Max(value = STORY_HEIGHT, message = INVALID) int creditY) {}
}
