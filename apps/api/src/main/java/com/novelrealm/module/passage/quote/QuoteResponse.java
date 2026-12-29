package com.novelrealm.module.passage.quote;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.quotecard.QuoteCardResponse;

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
        @Nullable ChapterRefResponse chapterRef
) {
    static QuoteResponse from(PassageAnnotationEntity quote, QuotePlace place) {
        return from(quote, place, null, null);
    }

    static QuoteResponse from(PassageAnnotationEntity quote, QuotePlace place, @Nullable Long publishedPostId,
            @Nullable QuoteCardResponse card) {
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
                card,
                novel.author(),
                quote.isSpoiler(),
                place.located().novel(novel.id(), chapter.id()),
                place.located().chapter(chapter.id()));
    }

    /** The chapter of a quote, its novel, and the locators of the page that holds it. */
    record QuotePlace(ChapterResponse chapter, NovelResponse novel, LocatorProjection located) {}
}
