package com.novelrealm.module.review;

import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.jspecify.annotations.Nullable;

/**
 * A reader's rating of a novel, with an optional text. The pair (user, novel) is unique in the table: a reader revises
 * their review rather than adding another.
 */
@Entity
@Table(name = "review")
class ReviewEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "novel_id", nullable = false, updatable = false)
    private Long novelId;

    @Column(nullable = false)
    private short rating;

    @Column(columnDefinition = "TEXT")
    private @Nullable String body;

    @Column(name = "is_spoiler", nullable = false)
    private boolean spoiler;

    @Column(name = "moderator_spoiler", insertable = false, updatable = false)
    private boolean moderatorSpoiler;

    // The text the team hid, out of the body until it is brought back or written again.
    @Column(name = "hidden_body", columnDefinition = "TEXT")
    private @Nullable String hiddenBody;

    @Column(name = "hidden_at")
    private @Nullable Instant hiddenAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ReviewEntity() {
    }

    /** The times are those of the creation until {@link #onCreate()} sets those of the insert. */
    ReviewEntity(Long userId, Long novelId, short rating, @Nullable String body) {
        Instant now = Instant.now();
        this.userId = userId;
        this.novelId = novelId;
        this.rating = rating;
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

    /**
     * A new text replaces the one the team hid. No text, or the hidden one sent again by an editor that still holds it,
     * changes the rating alone.
     */
    void revise(short newRating, @Nullable String newBody) {
        this.rating = newRating;

        if (hiddenBody != null && (newBody == null || newBody.equals(hiddenBody))) {
            return;
        }

        this.body = newBody;
        this.hiddenBody = null;
        this.hiddenAt = null;
    }

    boolean isSpoiler() {
        return spoiler || moderatorSpoiler;
    }

    boolean matches(short stars, @Nullable String text, @Nullable Boolean mark) {
        return rating == stars && Objects.equals(body, text) && (mark == null || spoiler == mark);
    }

    void markSpoiler(@Nullable Boolean mark) {
        if (mark != null) {
            spoiler = mark;
        }
    }

    Long getId() {
        return Objects.requireNonNull(id, "The review is not saved yet");
    }

    Long getUserId() {
        return userId;
    }

    Long getNovelId() {
        return novelId;
    }

    short getRating() {
        return rating;
    }

    @Nullable String getBody() {
        return body;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
