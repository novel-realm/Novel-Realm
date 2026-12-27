package com.novelrealm.module.passage.annotation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;

/**
 * The comments and reactions on the passages of the chapters. A passage is the block index and the text hash, with the
 * hashes of the blocks around it, not the index alone: two annotations on the same index may aim at different texts
 * when the chapter was ingested again between them, so the counts group by all of them and the service resolves each
 * anchor.
 */
public interface PassageAnnotationRepository extends JpaRepository<PassageAnnotationEntity, Long> {

    @Query("""
            select a.blockIndex as blockIndex,
                   a.textHash   as textHash,
                   a.prevHash   as prevHash,
                   a.nextHash   as nextHash,
                   a.emoji      as emoji,
                   count(a)     as total,
                   sum(case when a.userId = :userId then 1 else 0 end) as mine
            from PassageAnnotationEntity a
            where a.chapterId = :chapterId
              and a.kind = com.novelrealm.module.passage.annotation.PassageAnnotationKind.REACTION
              and a.userId not in :hidden
            group by a.blockIndex, a.textHash, a.prevHash, a.nextHash, a.emoji
            """)
    List<ReactionTallyProjection> tallyReactions(@Param("chapterId") Long chapterId, @Param("userId") Long userId,
            @Param("hidden") Collection<Long> hidden);

    /**
     * The comments the reader sees, as the threads show them: a reply under a root of a hidden author, or that the
     * reader reported, goes with it.
     */
    @Query("""
            select a.blockIndex as blockIndex,
                   a.textHash   as textHash,
                   a.prevHash   as prevHash,
                   a.nextHash   as nextHash,
                   count(a)     as total
            from PassageAnnotationEntity a left join a.parent root
            where a.chapterId = :chapterId
              and a.kind = com.novelrealm.module.passage.annotation.PassageAnnotationKind.COMMENT
              and a.deletedAt is null
              and a.userId not in :hidden and a.id not in :reported
              and (root is null or (root.userId not in :hidden and root.id not in :reported))
            group by a.blockIndex, a.textHash, a.prevHash, a.nextHash
            """)
    List<CommentTallyProjection> tallyComments(
            @Param("chapterId") Long chapterId, @Param("hidden") Collection<Long> hidden,
            @Param("reported") Collection<Long> reported);

    /**
     * The thread of a passage the reader sees, oldest first: a root of a hidden author, or that the reader reported,
     * goes with its replies. It is looked up by text hash, since the index shifts when the chapter is ingested again; the service then sets aside the
     * threads of identical blocks elsewhere in the chapter.
     */
    @Query("""
            select a from PassageAnnotationEntity a left join a.parent root
            where a.chapterId = :chapterId
              and a.textHash = :textHash
              and a.kind = com.novelrealm.module.passage.annotation.PassageAnnotationKind.COMMENT
              and a.userId not in :hidden and a.id not in :reported
              and (root is null or (root.userId not in :hidden and root.id not in :reported))
              and (a.deletedAt is null or (root is null and exists (
                  select r from PassageAnnotationEntity r
                  where r.parent = a and r.deletedAt is null and r.userId not in :hidden
                    and r.id not in :reported)))
            order by a.createdAt asc
            """)
    List<PassageAnnotationEntity> findThread(@Param("chapterId") Long chapterId, @Param("textHash") String textHash,
            @Param("hidden") Collection<Long> hidden, @Param("reported") Collection<Long> reported);

    /**
     * The reactions of the reader, every emoji, on every block of the chapter holding this text. Identical blocks
     * share the hash, and an anchor written before the chapter was ingested again may hold another index, so the
     * service keeps those that resolve to the block the reader tapped. The emoji is compared there too: a row stored
     * before the emojis were qualified may hold {@code ❤} where the reader now sends {@code ❤️}.
     */
    @Query("""
            select a from PassageAnnotationEntity a
            where a.chapterId = :#{#anchor.chapterId()}
              and a.textHash = :#{#anchor.textHash()}
              and a.userId = :userId
              and a.kind = com.novelrealm.module.passage.annotation.PassageAnnotationKind.REACTION
            """)
    List<PassageAnnotationEntity> findReactions(@Param("anchor") Anchor anchor, @Param("userId") Long userId);


    /** A reply, vote or reaction must finish before the message can be erased. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<PassageAnnotationEntity> findForInteractionByIdAndKind(Long id, PassageAnnotationKind kind);

    List<PassageAnnotationEntity> findByUserIdAndKindAndDeletedAtIsNullOrderByCreatedAtDesc(
            Long userId, PassageAnnotationKind kind, Pageable pageable);

    long countByUserIdAndKindAndDeletedAtIsNull(Long userId, PassageAnnotationKind kind);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PassageAnnotationEntity> findByIdAndUserId(Long id, Long userId);

    /**
     * Whether the spoiler gate of the database, {@code spoiler_open}, shows this annotation to the viewer: its author,
     * a reader who reached its chapter, or one whose setting permits it.
     */
    @Query(nativeQuery = true, value = """
            select spoiler_open(:viewerId, a.user_id, a.chapter_id)
            from passage_annotation a where a.id = :annotationId
            """)
    boolean isSpoilerOpen(@Param("annotationId") Long annotationId, @Param("viewerId") Long viewerId);

    /**
     * The chapters holding annotations written before the anchors kept their neighbours, which the backfill fills while
     * the server still holds the text. Only a comment keeps an excerpt, so the others wait with none; a comment whose
     * block is gone keeps none either, and comes back each time.
     */
    @Query(nativeQuery = true, value = """
            select distinct a.chapter_id from passage_annotation a
            where a.prev_hash is null and a.next_hash is null and a.excerpt is null
            order by a.chapter_id
            """)
    List<Long> findChaptersAwaitingNeighbours();

    /** The reactions, comments, quotes and highlights of a chapter that still wait for their neighbours. */
    @Query("""
            select a from PassageAnnotationEntity a
            where a.chapterId = :chapterId
              and a.prevHash is null and a.nextHash is null and a.excerpt is null
            """)
    List<PassageAnnotationEntity> findAwaitingNeighbours(@Param("chapterId") Long chapterId);

    /**
     * Fills the neighbours of a row written before the anchors kept them, and the excerpt of a comment, unless it got
     * them meanwhile.
     *
     * @return 1 when the row was filled, 0 otherwise
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            update passage_annotation
            set prev_hash = :prevHash, next_hash = :nextHash, excerpt = :excerpt
            where id = :annotationId and prev_hash is null and next_hash is null and excerpt is null
            """)
    int fillNeighbours(@Param("annotationId") Long annotationId, @Param("prevHash") @Nullable String prevHash,
            @Param("nextHash") @Nullable String nextHash, @Param("excerpt") @Nullable String excerpt);

    interface ReactionTallyProjection {
        int getBlockIndex();

        String getTextHash();

        @Nullable String getPrevHash();

        @Nullable String getNextHash();

        String getEmoji();

        long getTotal();

        /** 1 when the reader put this emoji, 0 otherwise: one row at most per reader, anchor and emoji. */
        long getMine();
    }

    interface CommentTallyProjection {
        int getBlockIndex();

        String getTextHash();

        @Nullable String getPrevHash();

        @Nullable String getNextHash();

        long getTotal();
    }
}
