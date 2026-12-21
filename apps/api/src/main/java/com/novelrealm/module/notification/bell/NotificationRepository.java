package com.novelrealm.module.notification.bell;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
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

    /** Includes the rows the recipient had muted, which the entity filter would leave behind. */
    @Modifying
    @Query(value = "DELETE FROM notification WHERE user_id = :id", nativeQuery = true)
    void deleteBellOf(@Param("id") Long id);

    /** Include muted recipients too. Their stored excerpts must disappear in the same transaction. */
    @Query(value = """
            SELECT DISTINCT user_id FROM notification
            WHERE comment_kind = :kind AND comment_id = :id ORDER BY user_id
            """, nativeQuery = true)
    List<Long> findRecipientsOf(@Param("kind") String kind, @Param("id") Long id);

    /** An edit must not wake a previous recipient again, even after removing and adding their mention. */
    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM notification WHERE comment_kind = :kind AND comment_id = :id
                AND user_id = :recipient AND type IN ('COMMENT_REPLY', 'MENTION'))
            """, nativeQuery = true)
    boolean alreadyNotified(@Param("kind") String kind, @Param("id") Long id, @Param("recipient") Long recipient);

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
                AND NOT social_hidden(n.user_id, n.actor_id) AND u.deleted_at IS NULL
            """, nativeQuery = true)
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
     * The open group of reactions on a message of the user: its unread REACTION line. The lock of the bell keeps two
     * first reactions from opening two; were there two, the latest takes the next. A group whose latest reactor the user
     * hides is out of the bell, so it is not grown: the next reaction opens one the bell shows.
     */
    @Query(value = """
            SELECT n.id FROM notification n
            WHERE n.user_id = :userId
              AND n.type = 'REACTION' AND NOT n.reminder
              AND n.comment_kind = :commentKind
              AND n.comment_id = :commentId
              AND NOT n.is_read
              AND NOT social_hidden(n.user_id, n.actor_id)
            ORDER BY n.seq DESC
            LIMIT 1
            """,
            nativeQuery = true)
    Optional<Long> findOpenReactionGroup(
            @Param("userId") Long userId,
            @Param("commentKind") String commentKind,
            @Param("commentId") Long commentId);

    /**
     * Adds a reaction to an open group: one more event, the latest reactor as its actor, and a new seq, so that the
     * line comes back to the top of the bell and to the clients that read {@code after}. The latest reactor acting
     * again, a vote for and then an emoji, is not counted twice: the clients name the count as people. Nothing when
     * the line was read meanwhile.
     *
     * @return 1 when the group grew, 0 when it was read
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE notification
            SET event_count = event_count + CASE WHEN actor_id = :actorId THEN 0 ELSE 1 END,
                actor_id = :actorId,
                updated_at = now(),
                seq = nextval('notification_seq')
            WHERE id = :id AND NOT is_read
            """,
            nativeQuery = true)
    int growReactionGroup(@Param("id") Long id, @Param("actorId") Long actorId);

    @Query(value = "SELECT social_hidden(:userId, :memberId)", nativeQuery = true)
    boolean hides(@Param("userId") Long userId, @Param("memberId") Long memberId);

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

    interface ChapterTitleProjection {
        Long getId();

        Integer getChapterNumber();

        String getTitle();
    }
}
