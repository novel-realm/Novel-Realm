package com.novelrealm.module.social.composer;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.NovelRefResponse;

/**
 * What the composer needs when it opens: whether the community rules were accepted, and whether an image may be attached
 * now. The three suggestions are always null: no app shows them, and one already installed still expects their fields.
 */
public record ComposerContextResponse(boolean termsAccepted, boolean imagesAllowed, @Nullable SuggestedChapter chapter,
        @Nullable SuggestedQuote quote, @Nullable SuggestedNovel finished) {

    /** The last chapter read in the last 48 hours. */
    public record SuggestedChapter(long novelId, String novelTitle, @Nullable String coverImageUrl, long chapterId,
            int chapterNumber, @Nullable NovelRefResponse novelRef, @Nullable ChapterRefResponse chapterRef) {}

    /** The newest quote of the last 7 days that no post carries, with what a card needs to print it. */
    public record SuggestedQuote(long quoteId, long novelId, String novelTitle, @Nullable String coverImageUrl,
            long chapterId, int chapterNumber, String chapterTitle, String quotedText,
            @Nullable NovelRefResponse novelRef, @Nullable ChapterRefResponse chapterRef) {}

    /** A completed novel whose last chapter was read in the last 7 days. */
    public record SuggestedNovel(long novelId, String novelTitle, @Nullable String coverImageUrl,
            @Nullable NovelRefResponse novelRef) {}
}
