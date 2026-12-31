package com.novelrealm.module.passage.quote;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;

/**
 * The quotes of the readers, the annotations of kind {@code QUOTE}. The paged listing carries no {@code order by}: the
 * {@link Pageable} brings it, and an order written here would come first and silence it.
 */
interface QuoteRepository extends JpaRepository<PassageAnnotationEntity, Long> {

    String QUOTES_OF_THE_READER = """
            from passage_annotation a
            join chapters c on c.id = a.chapter_id
            join novels n on n.id = c.novel_id
            where a.user_id = :#{#search.userId()} and a.kind = 'QUOTE'
              and a.created_at >= :#{#search.since()}
              and (:#{#search.novelIds().isEmpty()} or n.id in (:#{#search.novelIds()}))
              and (:#{#search.pattern()} = '%' or exists (
                  select 1 from (values (a.quoted_text), (n.title), (c.title)) as candidate(words)
                  where replace(search_fold(candidate.words), '’', '''')
                      like replace(search_fold(:#{#search.pattern()}), '’', '''') escape '!'
              ))
            """;

    @Modifying
    @Query(nativeQuery = true, value = """
            DELETE FROM passage_annotation WHERE user_id = :member AND kind IN ('HIGHLIGHT', 'QUOTE')
            """)
    void deletePrivateAnnotations(@Param("member") Long member);

    @Query(nativeQuery = true, value = "select a.* " + QUOTES_OF_THE_READER,
            countQuery = "select count(*) " + QUOTES_OF_THE_READER)
    Page<PassageAnnotationEntity> findQuotes(@Param("search") QuoteSearch search, Pageable pageable);

    @Query("""
            select a.chapterId as chapterId, count(a) as count
            from PassageAnnotationEntity a
            where a.userId = :userId
              and a.kind = com.novelrealm.module.passage.annotation.PassageAnnotationKind.QUOTE
            group by a.chapterId
            """)
    List<ChapterQuoteCountProjection> countQuotesByChapter(@Param("userId") Long userId);

    @Query("""
            select a from PassageAnnotationEntity a
            where a.userId = :userId
              and a.chapterId = :chapterId
              and a.kind = com.novelrealm.module.passage.annotation.PassageAnnotationKind.QUOTE
            order by a.blockIndex, a.startOffset, a.id
            """)
    List<PassageAnnotationEntity> findInChapter(@Param("userId") Long userId, @Param("chapterId") Long chapterId);

    /**
     * The publications of these quotes by their reader, read from the table of the social module: that module depends on
     * this one, so the reverse goes through the database, never through its code.
     */
    @Query(nativeQuery = true, value = """
            select p.quote_id as quoteId, max(p.id) as postId from social_post p
            where p.author_id = :userId and p.kind = 'QUOTE' and p.quote_id in (:quoteIds)
            group by p.quote_id
            """)
    List<PublishedQuoteProjection> findPublications(@Param("userId") Long userId, @Param("quoteIds") Collection<Long> quoteIds);

    /** The quotes of a reader over exactly this range, whose end block and words the caller compares. */
    @Query("""
            select a from PassageAnnotationEntity a
            where a.userId = :#{#range.userId()}
              and a.chapterId = :#{#range.chapterId()}
              and a.kind = com.novelrealm.module.passage.annotation.PassageAnnotationKind.QUOTE
              and a.blockIndex = :#{#range.blockIndex()}
              and a.startOffset = :#{#range.startOffset()}
              and a.endOffset = :#{#range.endOffset()}
            """)
    List<PassageAnnotationEntity> findSameRange(@Param("range") QuotedRange range);

    Optional<PassageAnnotationEntity> findByIdAndUserIdAndKind(Long id, Long userId, PassageAnnotationKind kind);

    interface PublishedQuoteProjection {
        Long getQuoteId();

        Long getPostId();
    }

    interface ChapterQuoteCountProjection {
        Long getChapterId();

        long getCount();
    }

    /** A range of a chapter as a reader quoted it, the offsets local to its first and last blocks. */
    record QuotedRange(Long userId, Long chapterId, int blockIndex, int startOffset, int endOffset) {
    }

    /** An empty selection searches every work in this reader's collection. */
    record QuoteSearch(Long userId, Collection<Long> novelIds, String pattern, Instant since) {
    }
}
