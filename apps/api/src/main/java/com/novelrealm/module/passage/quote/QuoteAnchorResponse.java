package com.novelrealm.module.passage.quote;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;

/**
 * The anchor of a quote as stored, for the app to place on its own blocks: the server holds no text of the chapter, so
 * {@code alive} is true and {@code blockIndex} is the index the quote was kept at. With them come the hash of its first
 * block and those of the blocks before and after it (absent at the ends of the chapter and on quotes kept before the
 * anchors kept them), the number of blocks it covers, and for a quote of several blocks the hash of the range, made of
 * the hashes of its blocks put end to end.
 * {@code novelRef} locates the edition of the chapter at its source and {@code chapterRef} the chapter, null for a
 * chapter without an address there.
 */
public record QuoteAnchorResponse(
        boolean alive,
        int blockIndex,
        Long chapterId,
        Long novelId,
        String textHash,
        @Nullable String prevHash,
        @Nullable String nextHash,
        int blockCount,
        @Nullable String rangeHash,
        @Nullable NovelRefResponse novelRef,
        @Nullable ChapterRefResponse chapterRef
) {
    static QuoteAnchorResponse of(ChapterResponse chapter, PassageAnnotationEntity quote, LocatorProjection located,
            boolean showTitle) {
        Anchor anchor = quote.anchor();
        QuoteSpan span = quote.getQuoteSpan();
        int blockCount = span == null ? 1 : span.endBlockIndex() - anchor.blockIndex() + 1;

        return new QuoteAnchorResponse(true, anchor.blockIndex(), chapter.id(), chapter.novelId(),
                anchor.textHash(), anchor.prevHash(), anchor.nextHash(), blockCount, span == null ? null : span.hash(),
                located.novel(chapter.novelId(), chapter.id()), located.chapter(chapter.id(), showTitle));
    }
}
