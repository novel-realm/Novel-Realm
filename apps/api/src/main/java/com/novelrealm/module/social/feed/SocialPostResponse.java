package com.novelrealm.module.social.feed;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.passage.quotecard.QuoteCardResponse;

/**
 * A post as one viewer may see it. The book is always shown; the content is null while the post is veiled for the
 * viewer, and the veil then gives the shape the content would take, never the content itself. {@code spoiler} says its
 * author declared it a spoiler, or that its quote is one, which the clients still veil with one tap once it is open; its
 * default lets a client built before it read a post. A withdrawn attachment leaves any separate caption on the
 * post. A deleted post has neither an author card nor content to display, but its visible replies stay readable.
 */
public record SocialPostResponse(long id, SocialPostKind kind, SocialActorResponse author, Instant publishedAt,
        @Nullable PostBookResponse book, boolean spoilerHidden, @Nullable PostContentResponse content,
        @Nullable PostVeilResponse veil, boolean mine, boolean takenDown, boolean reacted, long reactionCount,
        long replyCount, @Schema(defaultValue = "false") boolean spoiler,
        @Schema(defaultValue = "false") boolean deleted, @Schema(defaultValue = "false") boolean attachmentDeleted) {

    SocialPostResponse located(LocatorProjection locators) {
        return book == null ? this : new SocialPostResponse(id, kind, author, publishedAt,
                book.located(locators, !spoilerHidden), spoilerHidden, content, veil, mine, takenDown, reacted,
                reactionCount, replyCount, spoiler, deleted, attachmentDeleted);
    }

    public record SocialActorResponse(long id, String pseudo, @Nullable String avatarUrl,
            @Schema(defaultValue = "false") boolean deleted) {}

    /**
     * The novel a post hangs on, its author, and the chapter that veils it from the readers behind; the chapter's
     * title, which may give away what happens there, only once the post is open. {@code novelRef} locates the edition
     * of the chapter, or the work's default one, at its source; {@code chapterRef} the chapter, which names it with its
     * title, only once the post is open too, and null for a chapter without an address there.
     *
     * @param chapterUnnumbered whether the source gives the chapter no number: {@code chapterNumber} is then only its
     *                          place in the edition, which no reader knows it by
     */
    public record PostBookResponse(long novelId, String title, @Nullable String coverImageUrl, @Nullable Long chapterId,
            @Nullable Integer chapterNumber, @Nullable String chapterTitle, @Nullable String author,
            @Nullable NovelRefResponse novelRef, @Nullable ChapterRefResponse chapterRef,
            @Schema(defaultValue = "false") boolean chapterUnnumbered) {

        PostBookResponse located(LocatorProjection locators, boolean open) {
            return new PostBookResponse(novelId, title, coverImageUrl, chapterId, chapterNumber, chapterTitle, author,
                    locators.novel(novelId, chapterId), open ? locators.chapter(chapterId) : null, chapterUnnumbered);
        }
    }

    /**
     * The author's words, the quote or the review the post is about, read live, and its images in order. {@code card}
     * is the card the author designed for the quote, read live too, null while they designed none.
     */
    public record PostContentResponse(@Nullable String text, @Nullable String quotedText, @Nullable String reviewText,
            @Nullable Integer rating, @Nullable Long quoteId, @Nullable Long reviewId, List<PostMediaResponse> media,
            @Nullable QuoteCardResponse card) {}

    public record PostMediaResponse(String url, int width, int height, int colour, @Nullable String alt) {}

    /**
     * The room a veiled post keeps: its attachment's kind, ratio and dominant colour.
     *
     * @param reviewId the review the post shares, which a client that reported it knows the post by
     */
    public record PostVeilResponse(PostShape shape, @Nullable Float ratio, @Nullable Integer colour,
            @Nullable Long reviewId) {}

    public enum PostShape { TEXT, QUOTE, IMAGES }
}
