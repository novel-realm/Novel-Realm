package com.novelrealm.module.review;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ReviewRepository extends JpaRepository<ReviewEntity, Long> {

    Optional<ReviewEntity> findByUserIdAndNovelId(Long userId, Long novelId);

    Page<ReviewEntity> findByNovelIdAndUserIdNotInAndIdNotIn(
            Long novelId, Collection<Long> hidden, Collection<Long> reported, Pageable pageable);

    @Query(value = "SELECT id FROM social_post WHERE review_id = :review AND author_id = :author AND deleted_at IS NULL", nativeQuery = true)
    Optional<Long> publicationId(@Param("review") long review, @Param("author") long author);

    @Query(value = "SELECT social_review_open(:viewer, :work, false)", nativeQuery = true)
    boolean reviewTextVisible(@Param("viewer") long viewer, @Param("work") long work);

    @Query("""
            select coalesce(avg(r.rating), 0) as average, count(r) as count
            from ReviewEntity r
            where r.novelId = :novelId
            """)
    RatingSummary summarizeByNovelId(@Param("novelId") Long novelId);

    /** The number of reviews per rating; a rating nobody gave has no row. */
    @Query("""
            select r.rating as rating, count(r) as count
            from ReviewEntity r
            where r.novelId = :novelId
            group by r.rating
            """)
    List<RatingBucket> countByRating(@Param("novelId") Long novelId);

    interface RatingSummary {
        double getAverage();

        long getCount();
    }

    interface RatingBucket {
        int getRating();

        long getCount();
    }
}
