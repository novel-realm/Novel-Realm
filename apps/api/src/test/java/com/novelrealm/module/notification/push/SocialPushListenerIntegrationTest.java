package com.novelrealm.module.notification.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.social.feed.PostActivityEvent;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class SocialPushListenerIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private ApplicationEventPublisher events;
    @Autowired private TransactionTemplate transactions;
    @Autowired @Qualifier("publicationExecutor") private Executor publications;
    @MockitoBean(name = "pushExecutor") private Executor pushes;
    @MockitoBean private PushPort transport;
    @MockitoSpyBean private DataSource dataSource;

    private final String prefix = UUID.randomUUID().toString();
    private final List<Runnable> pending = new ArrayList<>();
    private final List<PushRequest> sent = new ArrayList<>();
    private long author;

    @BeforeEach
    void prepare() {
        author = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(prefix, prefix + "@example.test").query(Long.class).single();
        doAnswer(call -> pending.add(call.getArgument(0, Runnable.class))).when(pushes).execute(any());
        when(transport.send(any())).thenAnswer(call -> {
            sent.add(call.getArgument(0, PushRequest.class));

            return PushStatus.SENT;
        });
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM users WHERE pseudo LIKE ?").param(prefix + "%").update();
    }

    @Test
    void oneBatchChecksItsDevicesAndPendingReceiptsInTwoDatabaseTrips() throws Exception {
        follow(4);

        for (int member = 1; member <= 4; member++) {
            register(member, "phone-" + member, "1.14.0", "");
        }

        long post = publish();
        transactions.executeWithoutResult(status -> events.publishEvent(new PostActivityEvent.Published(post, null, Set.of())));
        CompletableFuture.runAsync(() -> {}, publications).get(20, TimeUnit.SECONDS);
        jdbc.sql("""
                UPDATE social_notice SET is_read = true
                WHERE post_id = ? AND user_id = (SELECT user_id FROM push_device WHERE token = 'phone-2')
                """).param(post).update();

        var connections = countDeliveryConnections();
        pending.forEach(Runnable::run);

        assertThat(sent).extracting(PushRequest::token).containsExactlyInAnyOrder("phone-1", "phone-3", "phone-4");
        assertThat(connections.get()).isLessThanOrEqualTo(2);
    }

    private AtomicInteger countDeliveryConnections() throws Exception {
        var worker = Thread.currentThread();
        var connections = new AtomicInteger();

        doAnswer(call -> {
            if (Thread.currentThread() == worker) {
                connections.incrementAndGet();
            }

            return call.callRealMethod();
        }).when(dataSource).getConnection();

        return connections;
    }

    @Test
    void thousandsOfFollowersShareTheQueueAndEachEnabledPhoneGetsOneHintPerPost() throws Exception {
        follow(2_000);
        register(1, "phone", "1.14.0", "");
        register(1, "tablet", "1.14.0", "MENTION,FOLLOWED_POST");
        register(1, "old", "1.13.0", "");
        register(2_000, "last", "dev", "POST_REPLY");
        long first = publish();
        long second = publish();

        transactions.executeWithoutResult(status -> {
            events.publishEvent(new PostActivityEvent.Published(first, null, Set.of()));
            events.publishEvent(new PostActivityEvent.Published(second, null, Set.of()));
            events.publishEvent(new PostActivityEvent.Published(first, null, Set.of()));
        });

        deliver();

        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE actor_id = ?").param(author)
                .query(Long.class).single()).isEqualTo(4_000);
        assertThat(pending).hasSizeLessThan(PushConfig.QUEUED_PUSHES);
        assertThat(sent).extracting(PushRequest::token).containsExactlyInAnyOrder("phone", "last", "phone", "last");
        assertThat(sent).allSatisfy(push -> {
            assertThat(push.data()).containsOnlyKeys("payloadType", "recipientId", "seq", "type")
                    .containsEntry("payloadType", "INBOX").containsEntry("type", "FOLLOWED_POST");
            assertThat(push.collapseKey()).isNull();
            assertThat(push.urgent()).isFalse();
        });
        assertThat(sent).extracting(push -> push.data().get("seq")).doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @CsvSource({"POST_MENTION, MENTION", "POST_COMMENT_REPLY, COMMENT_REPLY"})
    void onlyAnEnabledCurrentDeviceHearsOneHintForADirectNotice(String kind, String channel) throws Exception {
        follow(1);
        register(1, "phone", "1.14", "FOLLOWED_POST");
        register(1, "tablet", "1.14", channel);
        register(1, "old", "1.13.0", "");
        long reader = jdbc.sql("SELECT follower_id FROM social_follow WHERE followed_id = ?")
                .param(author).query(Long.class).single();
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(author).update();
        String path = "/api/social/posts";
        Map<String, ?> draft;

        if (kind.equals("POST_COMMENT_REPLY")) {
            long post = publish();
            long root = jdbc.sql("INSERT INTO social_reply(post_id, author_id, body) VALUES (?, ?, 'Question') RETURNING id")
                    .params(post, reader).query(Long.class).single();
            path += "/" + post + "/comments";
            draft = Map.of("body", "Secret", "parentId", root, "spoiler", true);
        } else {
            draft = Map.of("text", "Hello @" + prefix + "1", "mentionedUserIds", List.of(reader));
        }

        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(path).with(user(prefix + "@example.test")).header("Idempotency-Key", "hi")
                    .contentType(MediaType.APPLICATION_JSON).content(JsonMapper.shared().writeValueAsBytes(draft)))
                    .andExpect(status().isCreated());
        }

        deliver();

        assertThat(sent).singleElement().satisfies(push -> {
            assertThat(push.token()).isEqualTo("phone");
            assertThat(push.data()).containsOnlyKeys("payloadType", "recipientId", "seq", "type")
                    .containsEntry("payloadType", "INBOX").containsEntry("type", kind);
            assertThat(push.urgent()).isTrue();
        });
    }

    @Test
    void theHeartsOfACommentRingAsOneAndEachReplacesTheLastOnAPhoneAsleep() throws Exception {
        follow(3);
        long comment = jdbc.sql("INSERT INTO social_reply(post_id, author_id, body) VALUES (?, ?, 'Mine') RETURNING id")
                .params(publish(), author).query(Long.class).single();
        register(prefix, "phone", "1.15.0", "");

        heart(comment, 1);
        heart(comment, 2);
        deliver();
        heart(comment, 3);
        deliver();

        long line = jdbc.sql("SELECT id FROM social_notice WHERE reply_id = ?").param(comment).query(Long.class).single();
        assertThat(sent).hasSize(2).allSatisfy(push -> {
            assertThat(push.data()).containsEntry("type", "POST_COMMENT_REACTION");
            assertThat(push.collapseKey()).isEqualTo("post-comment-reaction-" + line);
            assertThat(push.urgent()).isFalse();
        });
    }

    private void heart(long comment, int member) throws Exception {
        mvc.perform(put("/api/social/comments/" + comment + "/vote").with(user(prefix + member + "@example.test"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"value\": 1, \"active\": true}")).andExpect(status().isOk());
    }

    @Test
    void theSameSwitchControlsRepliesAndARollbackQueuesNothing() throws Exception {
        follow(1);
        register(1, "phone", "1.14", "COMMENT_REPLY");
        register(1, "tablet", "1.14", "FOLLOWED_POST");
        long post = publish();
        long reply = jdbc.sql("INSERT INTO social_reply(post_id, author_id, body) VALUES (?, ?, 'Secret') RETURNING id")
                .params(post, author).query(Long.class).single();

        transactions.executeWithoutResult(status -> {
            events.publishEvent(new PostActivityEvent.Published(post, null, Set.of()));
            status.setRollbackOnly();
        });

        transactions.executeWithoutResult(status -> events.publishEvent(new PostActivityEvent.Published(post, reply, Set.of())));
        deliver();

        assertThat(sent).singleElement().satisfies(push -> {
            assertThat(push.token()).isEqualTo("phone");
            assertThat(push.data()).containsEntry("type", "FOLLOWED_REPLY");
        });
    }

    @Test
    void aClosingAccountCanRemoveItsPostWhileThePublicationWaits() throws Exception {
        follow(1);
        long post = publish();

        transactions.executeWithoutResult(status -> {
            jdbc.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(author).query(Long.class).single();
            CompletableFuture.runAsync(() -> transactions.executeWithoutResult(tx ->
                    events.publishEvent(new PostActivityEvent.Published(post, null, Set.of())))).join();
            awaitPublication();

            assertThat(jdbc.sql("SELECT id FROM social_post WHERE id = ? FOR UPDATE NOWAIT").param(post)
                    .query(Long.class).single()).isEqualTo(post);
            jdbc.sql("DELETE FROM users WHERE id = ?").param(author).update();
        });

        deliver();

        assertThat(pending).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE post_id = ?").param(post).query(Long.class).single()).isZero();
    }

    private void awaitPublication() {
        long start = System.nanoTime();

        while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(10)) {
            if (jdbc.sql("""
                    SELECT EXISTS (SELECT FROM pg_locks WHERE NOT granted AND pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                    """).query(Boolean.class).single()) {
                return;
            }

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }

        throw new AssertionError("Publication did not wait for the closing account");
    }

    private void follow(int number) {
        jdbc.sql("""
                WITH members AS (
                    INSERT INTO users(pseudo, email, created_at, updated_at)
                    SELECT :prefix || id, :prefix || id || '@example.test', now(), now() FROM generate_series(1, :number) id
                    RETURNING id)
                INSERT INTO social_follow(follower_id, followed_id, status, alerts)
                SELECT id, :author, 'FOLLOWING', 'POSTS_AND_REPLIES' FROM members
                """).param("prefix", prefix).param("number", number).param("author", author).update();
    }

    private long publish() {
        return jdbc.sql("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Secret') RETURNING id")
                .param(author).query(Long.class).single();
    }

    private void register(int member, String token, String version, String disabled) throws Exception {
        register(prefix + member, token, version, disabled);
    }

    private void register(String pseudo, String token, String version, String disabled) throws Exception {
        var body = Map.of("token", token, "appVersion", version, "notificationsEnabled", true,
                "socialEnabled", true, "reactionsEnabled", true, "disabledKinds", disabled);
        mvc.perform(post("/api/me/devices").with(user(pseudo + "@example.test")).contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.shared().writeValueAsBytes(body))).andExpect(status().isNoContent());
    }

    private void deliver() throws Exception {
        CompletableFuture.runAsync(() -> {}, publications).get(20, TimeUnit.SECONDS);
        pending.forEach(Runnable::run);
        pending.clear();
    }
}
