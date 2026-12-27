package com.novelrealm.module.review;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

import org.hibernate.validator.constraints.Range;
import org.jspecify.annotations.Nullable;

/** The signed-in reader's review of a novel: the rating is required, the text is optional. */
record UpsertReviewRequest(
        @NotNull(message = "{FIELD_REQUIRED}")
        @Range(min = UpsertReviewRequest.LOWEST_RATING, max = UpsertReviewRequest.HIGHEST_RATING,
                message = "{RATING_OUT_OF_RANGE}")
        @Schema(minimum = "1", maximum = "5")
        Integer rating,

        @Size(max = UpsertReviewRequest.MAX_BODY_LENGTH,
                message = "{REVIEW_TOO_LONG}")
        @Nullable String body,

        @Schema(description = "The review being edited. Zero creates only when absent. Omit for a legacy upsert.")
        @PositiveOrZero(message = "{INVALID_ID}")
        @Nullable Long expectedReviewId,

        @Nullable Boolean spoiler
) {
    static final int LOWEST_RATING = 1;
    static final int HIGHEST_RATING = 5;

    private static final int MAX_BODY_LENGTH = 2_000;

    UpsertReviewRequest(Integer rating, @Nullable String body) {
        this(rating, body, null, null);
    }
}
