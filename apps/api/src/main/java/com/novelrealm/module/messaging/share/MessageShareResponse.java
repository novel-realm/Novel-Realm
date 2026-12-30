package com.novelrealm.module.messaging.share;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardResponse;
import com.novelrealm.module.passage.quotecard.print.QuotePrintResponse;

/**
 * A share carries its message and quote marks together so an installed client can veil either one.
 *
 * @param chapterSourceNumber the number the source gives the chapter, which a veiled share shows too
 */
public record MessageShareResponse(long novelId, String novelTitle, @Nullable String coverUrl, @Nullable Long chapterId,
        @Nullable Integer chapterNumber, @Nullable Long quoteId, @Nullable Integer blockIndex, @Nullable String quoteText,
        boolean spoilerHidden, boolean spoiler, @Nullable NovelRefResponse novelRef, @Nullable ChapterRefResponse chapterRef,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String novelAuthor,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String chapterTitle,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(defaultValue = "false") @Nullable Boolean chapterUnnumbered,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable BigDecimal chapterSourceNumber,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable QuoteCardResponse card,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable QuotePrintResponse print) {}
