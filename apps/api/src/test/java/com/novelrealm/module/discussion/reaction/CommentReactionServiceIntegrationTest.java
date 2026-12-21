package com.novelrealm.module.discussion.reaction;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.message.SourceKind;

/**
 * Toggles that commit, each in a transaction of its own as in production: the test runs outside the rolled-back
 * transaction of a {@code @DataJpaTest}, and removes the reader it created, whose reactions go with it.
 */
@DataJpaTest
@Import({PostgresContainerConfiguration.class, com.novelrealm.module.account.directory.CommunityPolicyService.class, CommentReactionService.class, UserDirectoryService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommentReactionServiceIntegrationTest {

    /** No other test reacts on it, so the tallies are this reader's alone. */
    private static final long MESSAGE_ID = 900_000_007L;
    private static final String FIRE = "🔥";
    /** Odd, so that toggles run one after the other leave the emoji on the message. */
    private static final int TOGGLES = 7;
    private static final HiddenMembersProjection NOBODY = HiddenMembersProjection.none();

    @Autowired
    private CommentReactionService reactions;

    @Autowired
    private DataSource dataSource;

    private final String email = "comment-reactor-" + UUID.randomUUID().toString().substring(0, 8) + "@probe.test";
    private JdbcClient jdbc;
    private long readerId;

    @BeforeEach
    void createReader() {
        jdbc = JdbcClient.create(dataSource);
        readerId = jdbc.sql("""
                        INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                        VALUES (:pseudo, :email, 'LOCAL', now(), now()) RETURNING id
                        """)
                .param("pseudo", email.substring(0, email.indexOf('@')))
                .param("email", email)
                .query(Long.class)
                .single();
    }

    @AfterEach
    void removeReader() {
        jdbc.sql("DELETE FROM users WHERE id = :id").param("id", readerId).update();
    }

    @Test
    void togglesOfOneReaderAtOnceRunOneAfterTheOther() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(TOGGLES);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Void> toggle = () -> {
            start.await();
            reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, readerId, FIRE);

            return null;
        };

        try {
            List<Future<Void>> toggles = IntStream.range(0, TOGGLES).mapToObj(attempt -> pool.submit(toggle)).toList();
            start.countDown();

            for (Future<Void> attempt : toggles) {
                attempt.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(reactions.summarize(SourceKind.CHAPTER_COMMENT, List.of(MESSAGE_ID), readerId, NOBODY))
                .containsEntry(MESSAGE_ID, new CommentReactionsResponse(
                        MESSAGE_ID, List.of(new EmojiTallyResponse(FIRE, 1)), List.of(FIRE)));
        assertThat(reactions.toggle(SourceKind.CHAPTER_COMMENT, MESSAGE_ID, readerId, FIRE).reactions()).isEmpty();
    }
}
