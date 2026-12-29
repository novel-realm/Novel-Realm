package com.novelrealm.module.discussion.vote;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.SourceKind;

/**
 * The vote of a reader on a message: 1 for, -1 against. The neutral vote is the absence of a row, and the table is
 * unique on the message and the user. A message lives in one of two tables, so no foreign key ties the row to it.
 */
@Entity
@Table(name = "comment_vote")
class CommentVoteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_kind", nullable = false, length = 20)
    private SourceKind sourceKind;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private short value;

    /** When the reader voted this way: the list of hearts puts the latest first. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CommentVoteEntity() {
    }

    CommentVoteEntity(SourceKind sourceKind, Long sourceId, Long userId, short value) {
        this.sourceKind = sourceKind;
        this.sourceId = sourceId;
        this.userId = userId;
        this.value = value;
        this.createdAt = Instant.now();
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    void switchTo(short value) {
        this.value = value;
        this.createdAt = Instant.now();
    }

    Long getSourceId() {
        return sourceId;
    }

    Long getUserId() {
        return userId;
    }

    short getValue() {
        return value;
    }
}
