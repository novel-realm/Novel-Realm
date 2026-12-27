package com.novelrealm.module.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.novelrealm.PostgresContainerConfiguration;

@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class ReviewRepositoryTest {

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private ReviewRepository reviews;

    @Test
    void countsOnlyTheRatingsOfTheRequestedNovel() {
        long rated = novel("rated");
        long other = novel("other");
        entities.persist(new ReviewEntity(reader("first"), rated, (short) 4, null));
        entities.persist(new ReviewEntity(reader("second"), rated, (short) 5, "Great"));
        entities.persist(new ReviewEntity(reader("third"), other, (short) 1, null));

        assertThat(reviews.countByRating(rated))
                .extracting(ReviewRepository.RatingBucket::getRating)
                .containsExactlyInAnyOrder(4, 5);
    }

    @Test
    void returnsNoRatingsForANovelWithoutReviews() {
        long unrated = novel("unrated");

        assertThat(reviews.countByRating(unrated)).isEmpty();
    }

    @Test
    void countsTheReviewsOfOneNovelPerRating() {
        long rated = novel("rated");
        long other = novel("other");
        entities.persist(new ReviewEntity(reader("first"), rated, (short) 5, null));
        entities.persist(new ReviewEntity(reader("second"), rated, (short) 5, null));
        entities.persist(new ReviewEntity(reader("third"), rated, (short) 2, null));
        entities.persist(new ReviewEntity(reader("fourth"), other, (short) 2, null));

        List<ReviewRepository.RatingBucket> buckets = reviews.countByRating(rated);

        assertThat(buckets)
                .extracting(ReviewRepository.RatingBucket::getRating, ReviewRepository.RatingBucket::getCount)
                .containsExactlyInAnyOrder(tuple(5, 2L), tuple(2, 1L));
    }

    @Test
    void mapsTheUserAndTheNovelOfAReviewToTheirColumns() {
        long novel = novel("mapped");
        long reader = reader("mapper");
        entities.persistAndFlush(new ReviewEntity(reader, novel, (short) 3, "Fine"));
        entities.clear();

        ReviewEntity found = reviews.findByUserIdAndNovelId(reader, novel).orElseThrow();

        assertThat(found.getRating()).isEqualTo((short) 3);
        assertThat(found.getBody()).isEqualTo("Fine");
        assertThat(found.getCreatedAt()).isNotNull();
    }

    private long reader(String pseudo) {
        return insert("""
                INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                VALUES (:name, :name || '@example.com', 'LOCAL', now(), now()) RETURNING id
                """, pseudo);
    }

    private long novel(String slug) {
        return insert("""
                INSERT INTO novels (title, author, created_at, updated_at)
                VALUES ('Title ' || :name, 'Author', now(), now()) RETURNING id
                """, slug);
    }

    private long insert(String statement, String name) {
        return ((Number) entities.getEntityManager()
                .createNativeQuery(statement)
                .setParameter("name", name)
                .getSingleResult()).longValue();
    }
}
