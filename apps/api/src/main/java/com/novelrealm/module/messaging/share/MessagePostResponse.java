package com.novelrealm.module.messaging.share;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.messaging.projection.DirectMemberResponse;
import com.novelrealm.module.social.feed.SocialPostResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostContentResponse;

/** Installed clients draw the summary. Its excerpt keeps guillemets for 1.11.0 when {@code quoted} is true. */
public record MessagePostResponse(long postId, boolean available, @Nullable DirectMemberResponse author,
        @Nullable String excerpt, @Nullable String thumbnailUrl, @Nullable String bookTitle, boolean spoilerHidden,
        boolean spoiler, @Schema(defaultValue = "false") boolean quoted,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Integer chapterNumber,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Integer rating,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable SocialPostResponse post) {

    /** The excerpt is short: the bubble shows three lines of it. */
    static final int EXCERPT = 280;

    static MessagePostResponse of(long postId, @Nullable SocialPostResponse post, boolean preview, boolean messageMarked) {
        if (post == null || post.takenDown() || post.deleted()) {
            return new MessagePostResponse(postId, false, null, null, null, null, false, messageMarked, false, null, null, null);
        }

        var author = new DirectMemberResponse(post.author().id(), post.author().pseudo(), post.author().avatarUrl(),
                post.author().deleted());
        var book = post.book();
        var content = post.content();
        var rating = content != null ? content.rating() : post.veil() == null ? null : post.veil().rating();
        boolean marked = messageMarked || (post.spoiler() && !post.mine());
        boolean hidden = post.spoilerHidden() || (preview && marked);

        return new MessagePostResponse(postId, true, author, hidden || content == null ? null : excerpt(content),
                hidden || content == null ? null : thumbnail(content), book == null ? null : book.title(), hidden,
                marked, !hidden && content != null && quotes(content), book == null ? null : book.chapterNumber(), rating,
                preview ? null : post);
    }

    /** The author's words, else the quote between guillemets, else the review; blanks folded on one line. */
    private static @Nullable String excerpt(PostContentResponse content) {
        String words = hasWords(content) ? content.text()
                : content.quotedText() != null ? "« " + content.quotedText().strip() + " »" : content.reviewText();

        if (words == null || words.isBlank()) {
            return null;
        }

        String line = words.replaceAll("\\s+", " ").strip();
        int length = line.codePointCount(0, line.length());

        return length <= EXCERPT ? line : line.substring(0, line.offsetByCodePoints(0, EXCERPT)).strip() + "…";
    }

    private static boolean hasWords(PostContentResponse content) {
        return content.text() != null && !content.text().isBlank();
    }

    /** Whether the {@link #excerpt} is the quote. */
    private static boolean quotes(PostContentResponse content) {
        return !hasWords(content) && content.quotedText() != null;
    }

    private static @Nullable String thumbnail(PostContentResponse content) {
        if (!content.media().isEmpty()) {
            return content.media().getFirst().url();
        }

        if (content.print() != null) {
            return content.print().imageUrl();
        }

        return content.card() == null ? null : content.card().photoUrl();
    }
}
