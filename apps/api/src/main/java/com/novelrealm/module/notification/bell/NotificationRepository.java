package com.novelrealm.module.notification.bell;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.novelrealm.module.discussion.message.SourceKind;

interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {

    /** The first key of the advisory locks of the bells; the second is the id of the user. */
    int BELL_LOCK = 0x62656C6C;

    /** The newest first, by offset pages: the bell as a user scrolls it. */
    @Query("""
            select x from NotificationEntity x
            where x.userId = :userId
              and (:unreadOnly = false or x.read = false)
            order by x.seq desc
            """)
    Page<NotificationEntity> findForUser(
            @Param("userId") Long userId,
            @Param("unreadOnly") boolean unreadOnly,
            Pageable pageable);

    /** What came or grew after a seq, oldest first: a client takes a page, moves its cursor to its end, asks again. */
    @Query("""
            select x from NotificationEntity x
            where x.userId = :userId
              and x.seq > :after
              and (:unreadOnly = false or x.read = false)
            order by x.seq asc
            """)
    Page<NotificationEntity> findForUserAfter(
            @Param("userId") Long userId,
            @Param("after") long after,
            @Param("unreadOnly") boolean unreadOnly,
            Pageable pageable);

    /**
     * Serializes the writers of the bell of a user until the end of the transaction. A seq is drawn when the row is
     * written, not when it commits: without the lock, a notification drawn first but committed last would land behind
     * the cursor of a client that read {@code after} in between, and never reach it. Every insert of a notification
     * and every new seq of a group takes it first, in the same transaction. Ids past the range of an int share a lock
     * with another user, which only serializes them more.
     */
    default void lockBellOf(Long userId) {
        lockBell(BELL_LOCK, userId.intValue());
    }

    @Query(value = "SELECT count(*) FROM (SELECT pg_advisory_xact_lock(:bell, :userKey)) AS locked",
            nativeQuery = true)
    long lockBell(@Param("bell") int bell, @Param("userKey") int userKey);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM users WHERE id = :id AND deleted_at IS NULL FOR KEY SHARE
            )
            """, nativeQuery = true)
    boolean lockActiveRecipient(@Param("id") Long id);

    /** A mention can replace a follower notice on the same row while delivery waits. */
    @Query(value = """
            SELECT s.seq FROM unnest(CAST(:ids AS bigint[]), CAST(:recipients AS bigint[]), CAST(:sequences AS bigint[]))
                AS queued(id, user_id, seq)
            JOIN social_notice s USING (id, user_id, seq)
            JOIN users u ON s.actor_id = u.id
            WHERE NOT s.is_read AND NOT s.reminder AND (u.deleted_at IS NULL OR s.kind = 'POST_COMMENT_REACTION')
                AND social_notice_visible(s)
            """, nativeQuery = true)
    Set<Long> findEligibleSocialSequences(@Param("ids") Long[] ids, @Param("recipients") Long[] recipients,
            @Param("sequences") Long[] sequences);

    /** Includes the rows the recipient had muted, which the entity filter would leave behind. */
    @Modifying
    @Query(value = "DELETE FROM notification WHERE user_id = :id", nativeQuery = true)
    void deleteBellOf(@Param("id") Long id);

    /** A mark on the root also changes the excerpts of earlier answers, including muted recipients' copies. */
    @Query(value = """
            SELECT DISTINCT user_id FROM notification
            WHERE comment_kind = :kind AND comment_id IN (
                SELECT CAST(:id AS bigint)
                UNION ALL SELECT id FROM chapter_comment WHERE :kind = 'CHAPTER_COMMENT' AND parent_id = :id
                UNION ALL SELECT id FROM passage_annotation WHERE :kind = 'PASSAGE_COMMENT' AND parent_id = :id)
            ORDER BY user_id
            """, nativeQuery = true)
    List<Long> findRecipientsOf(@Param("kind") String kind, @Param("id") Long id);

    /** An edit must not wake a previous recipient again, even after removing and adding their mention. */
    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM notification WHERE comment_kind = :kind AND comment_id = :id
                AND user_id = :recipient AND type IN ('COMMENT_REPLY', 'MENTION'))
            """, nativeQuery = true)
    boolean alreadyNotified(@Param("kind") String kind, @Param("id") Long id, @Param("recipient") Long recipient);

    @Modifying
    @Query(value = """
            UPDATE notification SET excerpt = :excerpt
            WHERE comment_kind = :kind AND comment_id = :id AND excerpt IS DISTINCT FROM :excerpt
            """, nativeQuery = true)
    void reviseExcerpt(@Param("kind") String kind, @Param("id") Long id, @Param("excerpt") String excerpt);

    @Modifying
    @Query(value = "DELETE FROM notification WHERE comment_kind = :kind AND comment_id = :id", nativeQuery = true)
    void deleteForComment(@Param("kind") String kind, @Param("id") Long id);

    long countByUserIdAndReadFalse(Long userId);

    @Query("select coalesce(max(x.seq), 0) from NotificationEntity x where x.userId = :userId")
    long findLatestSeq(@Param("userId") Long userId);

    Optional<NotificationEntity> findByIdAndUserId(Long id, Long userId);

    /** A posted alert bearing a former name leaves the shade. Its row stays unread in the inbox. */
    @Query(value = """
            SELECT n.id FROM notification n LEFT JOIN users u ON u.id = n.actor_id
            WHERE n.user_id = :userId AND NOT n.is_read AND NOT n.reminder AND n.id IN (:ids)
                AND notification_listed(n.id, n.user_id, n.actor_id, n.type, n.comment_kind, n.comment_id)
                AND (n.type = 'REACTION' OR u.deleted_at IS NULL)
                AND """ + NotificationService.COMMENT_NOT_HIDDEN, nativeQuery = true)
    List<Long> findUnreadIds(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);

    @Modifying
    @Query("""
            update NotificationEntity x set x.read = true
            where x.userId = :userId and x.read = false and x.commentKind = :kind and x.commentId = :commentId
            """)
    int markCommentRead(@Param("userId") Long userId, @Param("kind") SourceKind kind,
            @Param("commentId") Long commentId);

    @Modifying(clearAutomatically = true)
    @Query("update NotificationEntity x set x.read = true where x.userId = :userId and x.read = false")
    int markAllRead(@Param("userId") Long userId);

    /**
     * The open group of reactions on a message of the user: its unread REACTION line, which the members behind it share
     * even when the user hides some of them. The lock of the bell keeps two first reactions from opening two; were
     * there two, the latest takes the next.
     */
    @Query(value = """
            SELECT n.id FROM notification n
            WHERE n.user_id = :userId
              AND n.type = 'REACTION' AND NOT n.reminder
              AND n.comment_kind = :commentKind
              AND n.comment_id = :commentId
              AND NOT n.is_read
            ORDER BY n.seq DESC
            LIMIT 1
            """,
            nativeQuery = true)
    Optional<Long> findOpenReactionGroup(
            @Param("userId") Long userId,
            @Param("commentKind") String commentKind,
            @Param("commentId") Long commentId);

    /**
     * Brings an open group back to the top of the bell, and to the clients that read {@code after}, under the name of
     * its latest reactor. How many stand behind it is counted when it is read.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE notification SET actor_id = :actorId, updated_at = now(), seq = nextval('notification_seq')
            WHERE id = :id
            """,
            nativeQuery = true)
    void renewReactionGroup(@Param("id") Long id, @Param("actorId") Long actorId);

    /** What the reactor put on the message since they were last announced belongs to the line. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            WITH reactions AS (
                UPDATE comment_reaction SET notice_id = :line
                WHERE source_kind = :kind AND source_id = :id AND user_id = :reactor AND notice_id IS NULL)
            UPDATE comment_vote SET notice_id = :line
            WHERE source_kind = :kind AND source_id = :id AND user_id = :reactor AND notice_id IS NULL AND value > 0
            """,
            nativeQuery = true)
    void linkReactions(@Param("line") Long line, @Param("kind") String kind, @Param("id") Long id,
            @Param("reactor") Long reactor);

    /** A vote turned against leaves its line, so that a later vote for is announced again. */
    @Modifying
    @Query(value = """
            UPDATE comment_vote SET notice_id = NULL
            WHERE source_kind = :kind AND source_id = :id AND user_id = :reactor AND value < 0 AND notice_id IS NOT NULL
            """,
            nativeQuery = true)
    void unlinkVoteAgainst(@Param("kind") String kind, @Param("id") Long id, @Param("reactor") Long reactor);

    /** A reaction whose member the recipient hides, or who left, keeps its line: the bell decides whether it shows. */
    @Modifying
    @Query(value = """
            DELETE FROM notification n WHERE n.type = 'REACTION' AND n.comment_kind = :kind AND n.comment_id = :id
                AND NOT EXISTS (SELECT 1 FROM comment_reaction r WHERE r.notice_id = n.id)
                AND NOT EXISTS (SELECT 1 FROM comment_vote v WHERE v.notice_id = n.id)
            """,
            nativeQuery = true)
    void deleteEmptyReactionGroups(@Param("kind") String kind, @Param("id") Long id);

    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM notification WHERE type = 'REACTION' AND comment_kind = :kind AND comment_id = :id)
            """, nativeQuery = true)
    boolean announcedReactions(@Param("kind") String kind, @Param("id") Long id);

    /** The members whose bell names the user, as an author or among those who reacted. */
    @Query(value = """
            SELECT user_id FROM notification WHERE actor_id = :id
            UNION SELECT n.user_id FROM comment_reaction r JOIN notification n ON n.id = r.notice_id WHERE r.user_id = :id
            UNION SELECT n.user_id FROM comment_vote v JOIN notification n ON n.id = v.notice_id WHERE v.user_id = :id
            """, nativeQuery = true)
    List<Long> findMembersToldOf(@Param("id") Long id);

    /** Who each line names, and how many people stand behind it. */
    @Query(value = "SELECT id, people[1] AS \"actorId\", cardinality(people) AS people FROM (SELECT n.id, "
            + NotificationService.PEOPLE + " AS people FROM notification n WHERE n.id IN (:ids)) line", nativeQuery = true)
    List<ShownActorProjection> findShownActors(@Param("ids") Collection<Long> ids);

    /** Whether the bell of a user announces what a member did about a comment, as it filters the lines it lists. */
    @Query(value = "SELECT notification_visible(:userId, :actorId, :kind, :commentId)", nativeQuery = true)
    boolean announces(@Param("userId") Long userId, @Param("actorId") Long actorId, @Param("kind") String kind,
            @Param("commentId") Long commentId);

    /** The notifications of a page whose excerpt shows to their recipient, as {@link NotificationService#OPEN_EXCERPT} says. */
    @Query(value = "SELECT n.id FROM notification n WHERE n.user_id = :viewer AND n.id IN (:ids) AND "
            + NotificationService.OPEN_EXCERPT, nativeQuery = true)
    List<Long> findOpenExcerpts(@Param("viewer") Long viewer, @Param("ids") Collection<Long> ids);

    /** Read in SQL from the catalog table, for the few columns the bell shows. */
    @Query(value = """
            SELECT c.id AS "id", c.chapter_number AS "chapterNumber", c.title AS "title"
            FROM chapters c
            WHERE c.id IN (:chapterIds)
            """,
            nativeQuery = true)
    List<ChapterTitleProjection> findChapterTitles(@Param("chapterIds") Collection<Long> chapterIds);

    interface ShownActorProjection {
        Long getId();

        @Nullable Long getActorId();

        Integer getPeople();
    }

    interface ChapterTitleProjection {
        Long getId();

        Integer getChapterNumber();

        String getTitle();
    }
}
