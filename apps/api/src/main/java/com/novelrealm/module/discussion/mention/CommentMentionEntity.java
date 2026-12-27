package com.novelrealm.module.discussion.mention;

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

/**
 * A mention resolved when its message was posted: who was meant and under which pseudo, so that a later rename keeps
 * both the link to the profile and the highlight in the body. The source can be a comment or a post, so no foreign key
 * ties the row to it: the module deleting a message deletes its mentions.
 */
@Entity
@Table(name = "comment_mention")
class CommentMentionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_kind", nullable = false, length = 20)
    private MentionKind sourceKind;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "mentioned_user_id", nullable = false)
    private Long mentionedUserId;

    @Column(nullable = false)
    private String handle;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CommentMentionEntity() {
    }

    CommentMentionEntity(MentionKind sourceKind, Long sourceId, Long mentionedUserId, String handle) {
        this.sourceKind = sourceKind;
        this.sourceId = sourceId;
        this.mentionedUserId = mentionedUserId;
        this.handle = handle;
        this.createdAt = Instant.now();
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    Long getSourceId() {
        return sourceId;
    }

    Long getMentionedUserId() {
        return mentionedUserId;
    }

    String getHandle() {
        return handle;
    }
}
