package com.novelrealm.module.passage.anchor;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;

/**
 * The passage an annotation hangs on, as stored when it was written, for a notification, a push or a link to land on
 * it: the app places it on its own blocks. {@code blockIndex} is the index of the block when the annotation was
 * written, a hint only; {@code textHash} the hash of the block, {@code prevHash} and {@code nextHash} those of the
 * blocks before and after it, absent at the ends of the chapter and on annotations written before the anchors kept
 * them. A quote covers {@code blockCount} blocks, with the hash of its range when they are several; {@code excerpt}
 * is the start of the block a comment hangs on, when it was kept.
 * {@code novelRef} locates the edition of the chapter at its source and {@code chapterRef} the chapter, null for a
 * chapter without an address there.
 */
record AnnotationAnchorResponse(
        long annotationId,
        PassageAnnotationKind kind,
        long chapterId,
        long novelId,
        int blockIndex,
        String textHash,
        @Nullable String prevHash,
        @Nullable String nextHash,
        int blockCount,
        @Nullable String rangeHash,
        @Nullable String excerpt,
        @Nullable NovelRefResponse novelRef,
        @Nullable ChapterRefResponse chapterRef
) {
    static AnnotationAnchorResponse of(PassageAnnotationEntity annotation, long novelId, LocatorProjection located,
            boolean showExcerpt) {
        Anchor anchor = annotation.anchor();
        QuoteSpan span = annotation.getQuoteSpan();
        int blockCount = span == null ? 1 : span.endBlockIndex() - anchor.blockIndex() + 1;

        return new AnnotationAnchorResponse(annotation.getId(), annotation.getKind(), anchor.chapterId(), novelId,
                anchor.blockIndex(), anchor.textHash(), anchor.prevHash(), anchor.nextHash(), blockCount,
                span == null ? null : span.hash(), showExcerpt ? annotation.getExcerpt() : null,
                located.novel(novelId, anchor.chapterId()), located.chapter(anchor.chapterId(), showExcerpt));
    }
}
