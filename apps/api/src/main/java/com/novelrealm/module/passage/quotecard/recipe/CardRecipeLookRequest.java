package com.novelrealm.module.passage.quotecard.recipe;

import static com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest.INVALID;
import static com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest.MAX_NAME;
import static com.novelrealm.module.passage.quotecard.recipe.CardRecipeRequest.PERCENT;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

@Schema(name = "CardRecipeLook")
public record CardRecipeLookRequest(
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String style,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String ground,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String tint,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String ink,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String accent,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String mark,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String frameColor,
        @Nullable @Min(value = 0, message = INVALID) @Max(value = PERCENT, message = INVALID) Integer markStrength,
        @Nullable @Min(value = 0, message = INVALID) @Max(value = PERCENT, message = INVALID) Integer dim,
        @Min(value = 0, message = INVALID) @Max(value = PERCENT, message = INVALID) int blur,
        @Nullable @DecimalMin(value = "0.34", message = INVALID) @DecimalMax(value = "0.68", message = INVALID) Float split,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String glow,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String matter,
        @Min(value = 0, message = INVALID) @Max(value = PERCENT, message = INVALID) int matterStrength,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String frame,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String voice,
        boolean bold, boolean italic, boolean capitals,
        @DecimalMin(value = "0.5", message = INVALID) @DecimalMax(value = "2", message = INVALID) float size,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String align,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String place,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String decor,
        @NotNull(message = INVALID) @Size(max = MAX_NAME, message = INVALID) String signature,
        boolean selfMarks) {}
