package com.novelrealm.module.social.feed;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.ChapterRefResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardResponse;
import com.novelrealm.module.passage.quotecard.print.QuotePrintResponse;
import com.novelrealm.platform.stream.InboxClient;

/**
 * A post as one viewer may see it. The book is always shown; the content is null while the post is veiled for the
 * viewer, and the veil then gives the shape the content would take, never the content itself. {@code spoiler} says its
 * author declared it a spoiler, or that its attachment is one, which the clients still veil with one tap once it is open; its
 * default lets a client built before it read a post. A withdrawn attachment leaves any separate caption on the
 * post. A deleted post has neither an author card nor content to display, but its visible replies stay readable.
 */
public record SocialPostResponse(long id, SocialPostKind kind, SocialActorResponse author, Instant publishedAt,
        @Nullable PostBookResponse book, boolean spoilerHidden, @Nullable PostContentResponse content,
        @Nullable PostVeilResponse veil, boolean mine, boolean takenDown, boolean reacted, long reactionCount,
        long replyCount, @Schema(defaultValue = "false") boolean spoiler,
        @Schema(defaultValue = "false") boolean deleted, @Schema(defaultValue = "false") boolean attachmentDeleted,
        @Schema(defaultValue = "false") boolean edited, Instant updatedAt) {

    /** Android 1.13 heads a marked post with the title of its chapter until {@code revealed} asks for it. */
    SocialPostResponse located(LocatorProjection locators, boolean revealed) {
        boolean titled = revealed || !InboxClient.ignoresMark(spoiler, mine);

        return book == null ? this : new SocialPostResponse(id, kind, author, publishedAt,
                book.located(locators, !spoilerHidden, titled), spoilerHidden, content, veil, mine, takenDown, reacted,
                reactionCount, replyCount, spoiler, deleted, attachmentDeleted, edited, updatedAt);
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
     * @param chapterSourceNumber the number the source gives the chapter, which a veiled post shows too
     */
    public record PostBookResponse(long novelId, String title, @Nullable String coverImageUrl, @Nullable Long chapterId,
            @Nullable Integer chapterNumber, @Nullable String chapterTitle, @Nullable String author,
            @Nullable NovelRefResponse novelRef, @Nullable ChapterRefResponse chapterRef,
            @Schema(defaultValue = "false") boolean chapterUnnumbered,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable BigDecimal chapterSourceNumber) {

        PostBookResponse located(LocatorProjection locators, boolean open, boolean titled) {
            var chapter = open ? locators.chapter(chapterId) : null;
            var heading = titled ? chapterTitle : null;

            return new PostBookResponse(novelId, title, coverImageUrl, chapterId, chapterNumber,
                    heading, author, locators.novel(novelId, chapterId),
                    chapter == null ? null : chapter.printed(chapterSourceNumber, heading), chapterUnnumbered, chapterSourceNumber);
        }
    }

    /** The caption, its mentions and media, and the selected quote print or the live review. */
    public record PostContentResponse(@Nullable String text, @Nullable String quotedText, @Nullable String reviewText,
            @Nullable Integer rating, @Nullable Long quoteId, @Nullable Long reviewId, List<PostMediaResponse> media,
            @Nullable QuoteCardResponse card, @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable PostGifResponse gif,
            List<MentionResponse> mentions,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable QuotePrintResponse print) {

        // Android 1.13 renders only media. A GIF supplies its own still for image-only views.
        public PostContentResponse {
            if (gif != null) {
                media = List.of(new PostMediaResponse(gif.previewUrl(), gif.width() == null ? 0 : gif.width(),
                        gif.height() == null ? 0 : gif.height(), 0, "GIF"));
            }
        }
    }

    public record PostGifResponse(String url, String previewUrl, @Nullable String id,
            @Nullable Integer width, @Nullable Integer height) {

        static @Nullable PostGifResponse read(ResultSet row) throws SQLException {
            String url = row.getString("gif_url");

            return url == null ? null : new PostGifResponse(url, row.getString("gif_preview_url"),
                    GifAttachment.favoriteKey(url, row.getString("gif_id")),
                    row.getObject("gif_width", Integer.class), row.getObject("gif_height", Integer.class));
        }

        static PostVeilResponse veil(ResultSet row) throws SQLException {
            int width = row.getInt("gif_width");
            int height = row.getInt("gif_height");
            float ratio = width > 0 && height > 0 ? Math.clamp((float) width / height, 0.5f, 3f) : 4f / 3f;

            return new PostVeilResponse(PostShape.IMAGES, ratio, null, null, null);
        }
    }

    public record PostMediaResponse(String url, int width, int height, int colour, @Nullable String alt) {}

    /**
     * The room a veiled post keeps: its attachment's kind, ratio and dominant colour.
     *
     * @param reviewId the review the post shares, which a client that reported it knows the post by
     */
    public record PostVeilResponse(PostShape shape, @Nullable Float ratio, @Nullable Integer colour,
            @Nullable Long reviewId, @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Integer rating) {}

    public enum PostShape { TEXT, QUOTE, IMAGES }
}
