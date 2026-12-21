package com.novelrealm.module.discussion.vote;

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

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.message.SourceKind;

/**
 * Votes that commit, each in a transaction of its own as in production: the test runs outside the rolled-back
 * transaction of a {@code @DataJpaTest}, and removes the reader it created, whose votes go with it.
 */
@DataJpaTest
@Import({PostgresContainerConfiguration.class, CommunityPolicyService.class, CommentVoteService.class, UserDirectoryService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CommentVoteServiceIntegrationTest {

    /** No other test votes on it, so the counts are this reader's alone. */
    private static final long MESSAGE_ID = 900_000_008L;
    private static final int FOR = 1;
    /** Odd, so that votes the same way run one after the other leave the vote in place. */
    private static final int VOTES = 7;
    private static final HiddenMembersProjection NOBODY = HiddenMembersProjection.none();

    @Autowired
    private CommentVoteService votes;

    @Autowired
    private DataSource dataSource;

    private final String email = "comment-voter-" + UUID.randomUUID().toString().substring(0, 8) + "@probe.test";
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
    void votesOfOneReaderAtOnceRunOneAfterTheOther() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(VOTES);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Void> vote = () -> {
            start.await();
            votes.vote(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, readerId, FOR);

            return null;
        };

        try {
            List<Future<Void>> attempts = IntStream.range(0, VOTES).mapToObj(attempt -> pool.submit(vote)).toList();
            start.countDown();

            for (Future<Void> attempt : attempts) {
                attempt.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(votes.summarize(SourceKind.PASSAGE_COMMENT, List.of(MESSAGE_ID), readerId, NOBODY))
                .containsEntry(MESSAGE_ID, new CommentVotesResponse(MESSAGE_ID, 1, 0, FOR));
        assertThat(votes.vote(SourceKind.PASSAGE_COMMENT, MESSAGE_ID, readerId, FOR))
                .isEqualTo(new CommentVotesResponse(MESSAGE_ID, 0, 0, 0));
    }
}
