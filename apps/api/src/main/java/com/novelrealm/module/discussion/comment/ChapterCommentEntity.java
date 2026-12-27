package com.novelrealm.module.discussion.comment;

import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.CommentProjection;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;

/**
 * A message under a chapter. Threads are one level deep: {@code parent} is null for a message that opens a thread, and
 * otherwise always a root, never a reply, which the service ensures.
 *
 * <p>A message is soft-deleted by its author: its row stays, so that the replies keep their thread, and it shows as a
 * tombstone while live replies remain.
 */
@Entity
@Table(name = "chapter_comment")
public class ChapterCommentEntity implements CommentProjection.InChapter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "chapter_id", nullable = false)
    private Long chapterId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private @Nullable ChapterCommentEntity parent;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "is_spoiler", nullable = false)
    private boolean spoiler;

    @Column(name = "moderator_spoiler", insertable = false, updatable = false)
    private boolean moderatorSpoiler;

    @Column(name = "gif_url", length = 500)
    private @Nullable String gifUrl;

    @Column(name = "gif_preview_url", length = 500)
    private @Nullable String gifPreviewUrl;

    @Column(name = "gif_id", length = 100)
    private @Nullable String gifId;

    @Column(name = "gif_width")
    private @Nullable Integer gifWidth;

    @Column(name = "gif_height")
    private @Nullable Integer gifHeight;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private @Nullable Instant deletedAt;

    // Set by the team beside deletedAt, on a message it can bring back.
    @Column(name = "hidden_at")
    private @Nullable Instant hiddenAt;

    protected ChapterCommentEntity() {
    }

    public ChapterCommentEntity(Long chapterId, Long userId, @Nullable ChapterCommentEntity parent, String body) {
        Instant now = Instant.now();
        this.chapterId = chapterId;
        this.userId = userId;
        this.parent = parent;
        this.body = body;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void attachGif(GifAttachment gif) {
        this.gifUrl = gif.url();
        this.gifPreviewUrl = gif.previewUrl();
        this.gifId = gif.providerId();
        this.gifWidth = gif.width();
        this.gifHeight = gif.height();
    }

    public void softDelete() {
        this.deletedAt = Instant.now();
        this.hiddenAt = null;
        this.body = "";
        this.gifUrl = null;
        this.gifPreviewUrl = null;
        this.gifId = null;
        this.gifWidth = null;
        this.gifHeight = null;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** The author can still withdraw a message the team hid, which nothing brings back then. */
    public boolean isWithdrawable() {
        return deletedAt == null || hiddenAt != null;
    }

    public boolean isRoot() {
        return parent == null;
    }

    /** The id the database assigns on the first save: asking for it before then fails. */
    public Long getId() {
        return Objects.requireNonNull(id, "The comment has no id before it is saved");
    }

    public Long getChapterId() {
        return chapterId;
    }

    public Long getUserId() {
        return userId;
    }

    public @Nullable ChapterCommentEntity getParent() {
        return parent;
    }

    /** The message that opens the thread: this one when it is a root, its parent otherwise. */
    public ChapterCommentEntity getThreadRoot() {
        return parent == null ? this : parent;
    }

    public String getBody() {
        return body;
    }

    public boolean isSpoiler() {
        return spoiler || moderatorSpoiler;
    }

    public boolean revise(String text, @Nullable Boolean mark) {
        boolean changed = !body.equals(text) || (mark != null && spoiler != mark);
        body = text;
        markSpoiler(mark);

        return changed;
    }

    public void markSpoiler(@Nullable Boolean mark) {
        if (mark != null) {
            spoiler = mark;
        }
    }

    public @Nullable String getGifUrl() {
        return gifUrl;
    }

    public @Nullable String getGifPreviewUrl() {
        return gifPreviewUrl;
    }

    public @Nullable String getGifId() {
        return gifId;
    }

    public @Nullable Integer getGifWidth() {
        return gifWidth;
    }

    public @Nullable Integer getGifHeight() {
        return gifHeight;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
