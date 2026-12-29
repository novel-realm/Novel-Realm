package com.novelrealm.module.passage.quote;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;

/**
 * A quote of the chapter being read, with the place {@link CreateQuoteRequest} gave it, for the app to mark its words
 * on the text it shows. {@code blockIndex} is the index the quote was kept at, a hint only: the hashes tell its first
 * block. {@code prevHash} and {@code nextHash} are absent at the ends of the chapter and on quotes kept before the
 * anchors kept them, {@code endBlockIndex} and {@code rangeHash} on a quote of a single block.
 */
record ChapterQuoteResponse(
        QuoteResponse quote,
        int blockIndex,
        int startOffset,
        int endOffset,
        @Nullable Integer endBlockIndex,
        String textHash,
        @Nullable String prevHash,
        @Nullable String nextHash,
        @Nullable String rangeHash
) {
    static ChapterQuoteResponse of(PassageAnnotationEntity kept, QuoteResponse quote) {
        Anchor anchor = kept.anchor();
        QuoteSpan span = kept.getQuoteSpan();

        return new ChapterQuoteResponse(quote, anchor.blockIndex(), kept.getStartOffset(), kept.getEndOffset(),
                span == null ? null : span.endBlockIndex(), anchor.textHash(), anchor.prevHash(), anchor.nextHash(),
                span == null ? null : span.hash());
    }
}
