package com.novelrealm.module.discussion.comment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChapterCommentRepository extends JpaRepository<ChapterCommentEntity, Long> {

    /**
     * The roots of the threads of a chapter that the reader sees; a deleted root stays only while it has live replies
     * the reader sees, as a tombstone. A root the reader {@code :reported}, or whose author is {@code :hidden}, goes with
     * its whole thread.
     */
    String THREAD_ROOTS = """
            from ChapterCommentEntity c
            where c.chapterId = :chapterId
              and c.parent is null
              and c.userId not in :hidden
              and c.id not in :reported
              and (c.deletedAt is null
                   or exists (select r from ChapterCommentEntity r
                              where r.parent = c and r.deletedAt is null and r.userId not in :hidden
                                and r.id not in :reported))
            """;

    @Query(value = "select c " + THREAD_ROOTS + " order by c.createdAt desc",
            countQuery = "select count(c) " + THREAD_ROOTS)
    Page<ChapterCommentEntity> findRootsRecent(
            @Param("chapterId") Long chapterId, @Param("hidden") Collection<Long> hidden,
            @Param("reported") Collection<Long> reported, Pageable pageable);

    @Query(value = "select c " + THREAD_ROOTS + """
             order by (select count(r2) from ChapterCommentEntity r2
                       where r2.parent = c and r2.deletedAt is null and r2.userId not in :hidden
                         and r2.id not in :reported) desc,
                      c.createdAt desc
            """,
            countQuery = "select count(c) " + THREAD_ROOTS)
    Page<ChapterCommentEntity> findRootsDiscussed(
            @Param("chapterId") Long chapterId, @Param("hidden") Collection<Long> hidden,
            @Param("reported") Collection<Long> reported, Pageable pageable);

    /** The live replies of the threads of a page, oldest first. */
    @Query("""
            select c from ChapterCommentEntity c
            where c.parent.id in :parentIds
              and c.deletedAt is null
            order by c.createdAt asc
            """)
    List<ChapterCommentEntity> findRepliesOf(@Param("parentIds") Collection<Long> parentIds);

    /** The live replies of the threads of a page that the reader sees, oldest first. */
    @Query("""
            select c from ChapterCommentEntity c
            where c.parent.id in :parentIds
              and c.deletedAt is null
              and c.userId not in :hidden
              and c.id not in :reported
            order by c.createdAt asc
            """)
    List<ChapterCommentEntity> findVisibleRepliesOf(
            @Param("parentIds") Collection<Long> parentIds, @Param("hidden") Collection<Long> hidden,
            @Param("reported") Collection<Long> reported);

    /** A reply, vote or reaction must finish before the message can be erased. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<ChapterCommentEntity> findForInteractionById(Long id);

    /**
     * The live messages of each of these chapters that the reader sees, as the threads show them: a reply under a root
     * of a hidden author, or that the reader reported, goes with it. A chapter without such a message has no row.
     */
    @Query("""
            select c.chapterId as chapterId, count(c) as count
            from ChapterCommentEntity c left join c.parent root
            where c.chapterId in :chapterIds
              and c.deletedAt is null
              and c.userId not in :hidden and c.id not in :reported
              and (root is null or (root.userId not in :hidden and root.id not in :reported))
            group by c.chapterId
            """)
    List<ChapterCommentCount> countByChapters(
            @Param("chapterIds") Collection<Long> chapterIds, @Param("hidden") Collection<Long> hidden,
            @Param("reported") Collection<Long> reported);

    /**
     * {@link #countByChapters} for every chapter of a novel, found by its novel rather than by an id per chapter: a
     * long novel would bind thousands of them.
     */
    @Query(value = """
            SELECT c.chapter_id AS "chapterId", count(*) AS "count"
            FROM chapter_comment c JOIN chapters ch ON ch.id = c.chapter_id
            LEFT JOIN chapter_comment root ON root.id = c.parent_id
            WHERE ch.novel_id = :novelId AND c.deleted_at IS NULL AND c.user_id NOT IN (:hidden)
              AND c.id NOT IN (:reported)
              AND (root.id IS NULL OR (root.user_id NOT IN (:hidden) AND root.id NOT IN (:reported)))
            GROUP BY c.chapter_id
            """, nativeQuery = true)
    List<ChapterCommentCount> countByNovel(@Param("novelId") long novelId, @Param("hidden") Collection<Long> hidden,
            @Param("reported") Collection<Long> reported);

    @Query("""
            select c.userId from ChapterCommentEntity c
            where c.chapterId = :chapterId
              and c.deletedAt is null
            group by c.userId
            order by max(c.createdAt) desc
            """)
    List<Long> findCommenterIds(@Param("chapterId") Long chapterId, Pageable pageable);


    List<ChapterCommentEntity> findByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long userId, Pageable pageable);

    long countByUserIdAndDeletedAtIsNull(Long userId);

    interface ChapterCommentCount {
        Long getChapterId();

        long getCount();
    }
}
