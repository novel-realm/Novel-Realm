package com.novelrealm.module.discussion.mention;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CommentMentionRepository extends JpaRepository<CommentMentionEntity, Long> {

    List<CommentMentionEntity> findBySourceKindAndSourceIdInOrderById(MentionKind sourceKind, Collection<Long> sourceIds);

    void deleteBySourceKindAndSourceIdIn(MentionKind sourceKind, Collection<Long> sourceIds);

    /** A mute, a report or a hidden post is kept from the writer: the link stays, and the bell of the member silent. */
    @Query(value = """
            SELECT u.id FROM users u JOIN social_reply r ON r.id = :comment JOIN social_post p ON p.id = r.post_id
            WHERE u.id IN (:candidates) AND social_in_audience(u.id, p.author_id) AND NOT social_blocked(u.id, p.author_id)
                AND social_reply_visible(u.id, r, true)
            """, nativeQuery = true)
    List<Long> readersOfPostComment(@Param("candidates") Collection<Long> candidates, @Param("comment") long comment);

    @Modifying
    @Query("delete from CommentMentionEntity m where m.mentionedUserId = :member")
    void deleteMentionsOf(@Param("member") Long member);
}
