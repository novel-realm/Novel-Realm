package com.novelrealm.module.passage.quote;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.passage.anchor.QuoteAnchorResponse;
import com.novelrealm.module.passage.anchor.QuoteCatalogService.QuotePlace;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardResponse;
import com.novelrealm.module.passage.quotecard.print.QuoteCardProjection;
import com.novelrealm.module.passage.quotecard.print.QuotePrintResponse;

/**
 * A quote of the collection, with the text frozen when it was captured. Its anchor is not here: {@link
 * ChapterQuoteResponse} adds it for the chapter being read, and {@link QuoteAnchorResponse} gives it for one quote, when
 * the reader goes back to it.
 * {@code publishedPostId} is the publication of the quote on the profile of its reader, null while it is private;
 * {@code card} the card its reader designed, null while they designed none; {@code novelAuthor} signs the card;
 * {@code spoiler} says its reader marked it as a spoiler, which veils its publication as the spoiler gate says.
 * {@code novelRef} locates the edition of the chapter at its source and {@code chapterRef} the chapter, null for a
 * chapter without an address there.
 */
record QuoteResponse(
        Long id,
        String quotedText,
        Long novelId,
        String novelTitle,
        @Nullable String novelCoverUrl,
        Long chapterId,
        int chapterNumber,
        String chapterTitle,
        Instant createdAt,
        @Nullable Long publishedPostId,
        @Nullable QuoteCardResponse card,
        @Nullable String novelAuthor,
        boolean spoiler,
        @Nullable NovelRefResponse novelRef,
        @Nullable ChapterRefResponse chapterRef,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable QuotePrintResponse print
) {
    static QuoteResponse from(PassageAnnotationEntity quote, QuotePlace place) {
        return from(quote, place, null, null);
    }

    static QuoteResponse from(PassageAnnotationEntity quote, QuotePlace place, @Nullable Long publishedPostId,
            @Nullable QuoteCardProjection card) {
        ChapterResponse chapter = place.chapter();
        NovelResponse novel = place.novel();

        return new QuoteResponse(
                quote.getId(),
                quote.getQuotedText(),
                novel.id(),
                novel.title(),
                novel.coverImageUrl(),
                chapter.id(),
                chapter.chapterNumber(),
                chapter.title(),
                quote.getCreatedAt(),
                publishedPostId,
                card == null ? null : card.card(),
                novel.author(),
                quote.isSpoiler(),
                place.located().novel(novel.id(), chapter.id()),
                place.located().chapter(chapter.id()),
                card == null ? null : card.print());
    }
}
