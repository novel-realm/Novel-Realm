package com.novelrealm.module.notification.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.review.ReviewActivityEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;

@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
@Import(PostgresContainerConfiguration.class)
class PublicationListenerConcurrencyTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private TransactionTemplate transactions;
    @Autowired private ApplicationEvents events;
    @Autowired private MockMvc mvc;

    private final String email = UUID.randomUUID() + "@example.test";
    private final AtomicInteger deliveries = new AtomicInteger();
    private long author;
    private long reader;
    private long novel;
    private long review;

    @BeforeEach
    void prepare() {
        reader = member(email);
        author = member("writer-" + email);
        jdbc.sql("INSERT INTO social_follow(follower_id, followed_id, status, alerts) VALUES (?, ?, 'FOLLOWING', 'REVIEWS')")
                .params(reader, author).update();
        novel = jdbc.sql("INSERT INTO novels(title, author, created_at, updated_at) VALUES ('Book', 'Writer', now(), now()) RETURNING id")
                .query(Long.class).single();
        review = jdbc.sql("""
                INSERT INTO review(user_id, novel_id, rating, created_at, updated_at)
                VALUES (?, ?, 4, now(), now()) RETURNING id
                """).params(author, novel).query(Long.class).single();
    }

    private long member(String address) {
        return jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(UUID.randomUUID().toString(), address).query(Long.class).single();
    }

    @AfterEach
    void clean() {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id IN (?, ?)").params(author, reader).update();
    }

    @Test
    void twoWorkersAnnouncingAReviewAndItsShareKeepOneLineAndOneDelivery() {
        var first = holdReview();
        long post = shareReview();

        worker().published(new PostActivityEvent.Published(post, null, Set.of()));
        first.join();

        assertThat(jdbc.sql("SELECT post_id FROM social_notice WHERE user_id = ?").param(reader)
                .query((row, index) -> row.getLong(1)).list()).containsExactly(post);
        assertThat(deliveries.get()).isOne();
    }

    @Test
    void withdrawingDuringPublicationRemovesTheReceiptEvenIfTheWorkerRetries() throws Exception {
        long post = shareReview();
        var publication = new PostActivityEvent.Published(post, null, Set.of());
        var first = hold(() -> worker().published(publication));

        mvc.perform(delete("/api/social/posts/{id}", post).with(user("writer-" + email))).andExpect(status().isNoContent());
        first.join();
        worker().published(publication);

        assertThat(deliveries.get()).isOne();
        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE user_id = ?").param(reader).query(Long.class).single()).isZero();
        assertThat(events.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId)).contains(reader);
    }

    private long shareReview() {
        return jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, review_id)
                VALUES (?, 'REVIEW', ?, ?) RETURNING id
                """).params(author, novel, review).query(Long.class).single();
    }

    @Test
    void unfollowWaitsForThePendingReceiptAndSignalsItsRemoval() throws Exception {
        var first = holdReview();

        mvc.perform(delete("/api/me/following/{id}", author).with(user(email))).andExpect(status().isNoContent());
        first.join();

        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE user_id = ?").param(reader).query(Long.class).single()).isZero();
        assertThat(events.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId)).contains(reader);
    }

    private PublicationListener worker() {
        return new PublicationListener(Runnable::run, jdbc, transactions, event -> {
            if (event instanceof SocialNoticeEvent.Publication batch) {
                deliveries.addAndGet(batch.notices().size());
            }
        });
    }

    private CompletableFuture<Void> holdReview() {
        return hold(() -> worker().reviewed(new ReviewActivityEvent.Created(review)));
    }

    private CompletableFuture<Void> hold(Runnable publish) {
        var ready = new CompletableFuture<Void>();
        var first = CompletableFuture.runAsync(() -> transactions.executeWithoutResult(status -> {
            publish.run();
            ready.complete(null);
            awaitContender();
        }));

        ready.orTimeout(10, TimeUnit.SECONDS).join();

        return first;
    }

    private void awaitContender() {
        long start = System.nanoTime();

        while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(10)) {
            if (jdbc.sql("SELECT EXISTS (SELECT FROM pg_locks WHERE NOT granted AND pg_backend_pid() = ANY(pg_blocking_pids(pid)))")
                    .query(Boolean.class).single()) {
                return;
            }

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(10));
        }

        throw new AssertionError("The second writer never waited on the first");
    }
}
