package com.novelrealm.module.review;

import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/**
 * The average, the count and the distribution of the ratings of a novel. The distribution always holds the five
 * ratings, from 5 down to 1, at zero when nobody gave one, so that the client draws the histogram as it comes.
 * Installed clients use reviewTextVisible to decide whether to show text. Each review now carries its own mark.
 */
record ReviewSummaryResponse(
        double average,
        long count,
        Map<Integer, Long> distribution,
        @Schema(defaultValue = "false") boolean reviewTextVisible,
        @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Nullable String novelAuthor
) {}
