package com.novelrealm.module.discussion.thread;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.message.CommentProjection;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;

/** The rows of a thread, before loading their authors and feedback. */
public record ThreadMessageProjection(Long id, Long userId, String body, boolean deleted, boolean edited,
        Instant createdAt, Instant updatedAt, boolean spoiler, @Nullable String gifUrl,
        @Nullable String gifPreviewUrl, @Nullable String gifId, @Nullable Integer gifWidth, @Nullable Integer gifHeight)
        implements CommentProjection {

    static ThreadMessageProjection chapter(ChapterCommentEntity comment) {
        boolean edited = comment.getUpdatedAt().isAfter(comment.getCreatedAt().plusSeconds(1));

        return new ThreadMessageProjection(comment.getId(), comment.getUserId(), comment.getBody(), comment.isDeleted(),
                edited, comment.getCreatedAt(), comment.getUpdatedAt(), comment.isSpoiler(), comment.getGifUrl(),
                comment.getGifPreviewUrl(), comment.getGifId(), comment.getGifWidth(), comment.getGifHeight());
    }

    /** The same message with {@code line} for all it says, and no GIF. */
    ThreadMessageProjection saying(String line) {
        return new ThreadMessageProjection(id, userId, line, deleted, edited, createdAt, updatedAt, spoiler, null, null, null, null, null);
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    @Nullable String favoriteKey() {
        return GifAttachment.favoriteKey(gifUrl, gifId);
    }
}
