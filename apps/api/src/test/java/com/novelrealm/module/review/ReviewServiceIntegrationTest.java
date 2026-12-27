package com.novelrealm.module.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.catalog.merge.WorkMergeLogService;
import com.novelrealm.module.catalog.merge.WorksMergedEvent;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/**
 * Reviews saved and deleted in transactions that commit, one per call as in production: the test runs outside the
 * rolled-back transaction of a {@code @DataJpaTest}, and removes the reader and the novel it created, with their review.
 */
@DataJpaTest
@Import({PostgresContainerConfiguration.class, com.novelrealm.module.account.directory.CommunityPolicyService.class, ReviewService.class, UserDirectoryService.class,
        WorkMergeLogService.class, NovelCatalogService.class, ReviewMergeListener.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReviewServiceIntegrationTest {

    private static final int CALLS = 20;
    private static final String DELETED = "deleted";

    @Autowired
    private ReviewService reviews;

    @MockitoBean
    private CommunityReportService reports;

    @Autowired
    private DataSource dataSource;

    @Autowired private NovelCatalogService novels;
    @Autowired private WorkMergeLogService log;
    @Autowired private ReviewMergeListener listener;
    @Autowired private TransactionTemplate transaction;

    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private final String email = "reviewer-" + suffix + "@probe.test";
    private JdbcClient jdbc;
    private long readerId;
    private long novelId;

    @BeforeEach
    void createReaderAndNovel() {
        jdbc = JdbcClient.create(dataSource);
        readerId = jdbc.sql("""
                        INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                        VALUES (:pseudo, :email, 'LOCAL', now(), now()) RETURNING id
                        """)
                .param("pseudo", "reviewer-" + suffix)
                .param("email", email)
                .query(Long.class).single();
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(readerId).update();
        novelId = jdbc.sql("""
                        INSERT INTO novels (title, author, created_at, updated_at)
                        VALUES (:title, 'Author', now(), now()) RETURNING id
                        """)
                .param("title", "reviews-" + suffix)
                .query(Long.class)
                .single();
    }

    @AfterEach
    void removeReaderAndNovel() {
        jdbc.sql("DELETE FROM work_merge WHERE absorbed_novel_id = ?").param(novelId).update();
        jdbc.sql("DELETE FROM users WHERE email = :email").param("email", email).update();
        Works.removeByTitle(jdbc, "reviews-" + suffix, "kept-" + suffix);
    }

    @Test
    void anEditThatWaitsForAMergeReachesTheSameReviewUnderItsNewWork() throws Exception {
        ReviewResponse original = reviews.upsert(email, novelId, new UpsertReviewRequest(2, "Before"));

        ReviewResponse saved = mergeWhileSaving(new UpsertReviewRequest(5, "After", original.id(), null));

        assertThat(saved.id()).isEqualTo(original.id());
        assertThat(reviews.getOwn(email, log.currentWorkOf(novelId)).body()).isEqualTo("After");
        assertThat(reviewsOfNovel()).isZero();
    }

    @Test
    void aFirstSaveDuringAMergeCanBeRetriedButAnOldEditCannotRestoreADeletedReview() throws Exception {
        var request = new UpsertReviewRequest(4, "First", 0L, null);

        ReviewResponse created = mergeWhileSaving(request);
        long kept = log.currentWorkOf(novelId);

        assertThat(reviews.upsert(email, novelId, request).id()).isEqualTo(created.id());
        assertThat(reviews.getOwn(email, kept).id()).isEqualTo(created.id());

        reviews.deleteOwn(email, kept, created.id());
        var edit = new UpsertReviewRequest(5, "Late edit", created.id(), null);

        assertThatThrownBy(() -> reviews.upsert(email, novelId, edit))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.code()).isEqualTo(ErrorKind.Platform.REQUEST_CONFLICT));
        assertThatThrownBy(() -> reviews.getOwn(email, kept)).isInstanceOf(ReviewNotFoundException.class);
    }

    private ReviewResponse mergeWhileSaving(UpsertReviewRequest request) throws Exception {
        try (var writer = Executors.newSingleThreadExecutor()) {
            Future<ReviewResponse> pending = transaction.execute(status -> {
                long kept = novels.create("kept-" + suffix, "Author", null);
                String title = novels.lockForMerge(kept, novelId).orElseThrow();
                var updating = writer.submit(() -> reviews.upsert(email, novelId, request));
                awaitWriter(updating);

                listener.onWorksMerged(new WorksMergedEvent(kept, novelId));
                novels.absorb(novelId);
                log.record(kept, novelId, title, readerId);

                return updating;
            });

            assertThat(pending).isNotNull();

            return pending.get(15, TimeUnit.SECONDS);
        }
    }

    /** Wait for a statement blocked by this merge, independent of other tests in the same database. */
    private void awaitWriter(Future<?> pending) {
        long start = System.nanoTime();

        while (!pending.isDone() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(10)) {
            if (jdbc.sql("""
                    SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted
                        AND pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                    """).query(Boolean.class).single()) {
                return;
            }

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }

        throw new AssertionError("The review update never waited for the merge");
    }

    @Test
    void firstReviewsOfOneNovelAtOnceAllSaveTheOneReview() throws Exception {
        List<Object> saved = atOnce(attempt -> reviews.upsert(email, novelId, new UpsertReviewRequest(4, null)));

        assertThat(saved).hasSize(CALLS).allMatch(ReviewResponse.class::isInstance);
        assertThat(reviewsOfNovel()).isOne();
    }

    @Test
    void savesAndDeletesOfOneReviewAtOnceEndEachWithoutAServerError() throws Exception {
        reviews.upsert(email, novelId, new UpsertReviewRequest(3, null));

        List<Object> outcomes = atOnce(attempt -> {
            if (attempt % 2 == 0) {
                return reviews.upsert(email, novelId, new UpsertReviewRequest(5, "Encore"));
            }

            reviews.deleteOwn(email, novelId, null);

            return DELETED;
        });

        assertThat(outcomes).hasSize(CALLS).allMatch(outcome -> outcome instanceof ReviewResponse
                || DELETED.equals(outcome) || outcome instanceof ReviewNotFoundException);
        assertThat(reviewsOfNovel()).isBetween(0L, 1L);
    }

    /** Starts the calls together and answers what each returned, or the exception it threw. */
    private List<Object> atOnce(IntFunction<Object> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(CALLS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> calls = IntStream.range(0, CALLS).mapToObj(attempt -> pool.submit(() -> {
            start.await();

            try {
                return call.apply(attempt);
            } catch (RuntimeException exception) {
                return (Object) exception;
            }
        })).toList();

        List<Object> outcomes = new ArrayList<>();

        try {
            start.countDown();

            for (Future<Object> attempt : calls) {
                outcomes.add(attempt.get(30, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }

        return outcomes;
    }

    private long reviewsOfNovel() {
        return jdbc.sql("SELECT count(*) FROM review WHERE novel_id = :novel")
                .param("novel", novelId)
                .query(Long.class)
                .single();
    }
}
