package com.novelrealm.module.messaging.share;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.messaging.projection.DirectMemberResponse;
import com.novelrealm.module.social.feed.SocialPostResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.PostContentResponse;

/**
 * A post of the Fil shared in a message, read live with the rights of the member who reads the message. Once the post
 * is deleted, taken down or out of their reach, it is {@code available: false} and gives nothing else; while it is
 * veiled for them, it gives its author and its book, never its words or its image. {@code spoiler} says the post is
 * marked as a spoiler, by its author or through its quote, which the clients still veil with one tap once open.
 *
 * @param quoted whether the excerpt is the quote of the post. Its guillemets stay for the app 1.11.0, which draws it as it
 *               comes; a client that knows this field puts the marks of its own language in their place.
 */
public record MessagePostResponse(long postId, boolean available, @Nullable DirectMemberResponse author,
        @Nullable String excerpt, @Nullable String thumbnailUrl, @Nullable String bookTitle, boolean spoilerHidden,
        boolean spoiler, @Schema(defaultValue = "false") boolean quoted) {

    /** The excerpt is short: the bubble shows three lines of it. */
    static final int EXCERPT = 280;

    static MessagePostResponse of(long postId, @Nullable SocialPostResponse post) {
        if (post == null || post.takenDown() || post.deleted()) {
            return new MessagePostResponse(postId, false, null, null, null, null, false, false, false);
        }

        var author = new DirectMemberResponse(post.author().id(), post.author().pseudo(), post.author().avatarUrl(),
                post.author().deleted());
        var content = post.content();
        String title = post.book() == null ? null : post.book().title();

        return new MessagePostResponse(postId, true, author, content == null ? null : excerpt(content),
                content == null ? null : thumbnail(content), title, post.spoilerHidden(), post.spoiler(),
                content != null && quotes(content));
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

    /** The first image, else the photo the quote's card is drawn on. */
    private static @Nullable String thumbnail(PostContentResponse content) {
        if (!content.media().isEmpty()) {
            return content.media().getFirst().url();
        }

        return content.card() == null ? null : content.card().photoUrl();
    }
}
