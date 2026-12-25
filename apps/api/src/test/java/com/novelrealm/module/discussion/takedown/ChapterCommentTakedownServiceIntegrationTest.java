package com.novelrealm.module.discussion.takedown;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import jakarta.persistence.EntityManager;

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
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.supervision.SuspendedMemberGateTest.MemberApi;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.notification.read.NotificationReadEvent;

/** Alice opens a thread, Bob answers her with a mention of Carol: Bob's answer is the one the team hides. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
@RecordApplicationEvents
@Transactional
class ChapterCommentTakedownServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private EntityManager entities;
    @Autowired private ApplicationEvents events;
    @Autowired private ChapterCommentTakedownService takedowns;

    private MemberApi api;
    private long alice;
    private long bob;
    private long carol;
    private String thread;
    private long answer;

    @BeforeEach
    void discuss() throws Exception {
        var rows = new Rows(jdbc);
        api = new MemberApi(mvc, jdbc, entities);
        alice = rows.member("Alice", 30);
        bob = rows.member("Bob", 30);
        carol = rows.member("Carol", 30);
        long chapter = rows.chapter(rows.novel("Lantern City", "chikari", 1), 1);
        thread = "/api/chapters/" + chapter + "/comments";
        api.acceptTerms(bob);
        long root = rows.comments(alice, chapter, "What a chapter", 1);
        answer = api.call(bob, "POST", thread, """
                {"parentId": %d, "body": "Shut up @Carol", "mentionedUserIds": [%d]}
                """.formatted(root, carol)).json().get("id").asLong();
        api.call(alice, "PUT", "/api/comments/" + answer + "/vote", "{\"value\": 1}");
    }

    @Test
    void aHiddenCommentLeavesTheThreadAndTheBellsUntilItIsRestored() throws Exception {
        var before = api.get(carol, thread);
        assertThat(unread()).isEqualTo(Map.of("Alice", 1L, "Bob", 1L, "Carol", 1L));

        assertThat(takedowns.hide(answer)).isTrue();

        assertThat(api.get(carol, thread).toString()).doesNotContain("Shut up");
        assertThat(unread()).isEqualTo(Map.of("Alice", 0L, "Bob", 0L, "Carol", 0L));
        assertThat(events.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId)).contains(alice, bob, carol);
        assertThat(takedowns.hide(answer)).as("nothing left to hide").isFalse();

        takedowns.restore(answer);

        assertThat(api.get(carol, thread)).isEqualTo(before);
        assertThat(unread()).isEqualTo(Map.of("Alice", 1L, "Bob", 1L, "Carol", 1L));
    }

    @Test
    void itsAuthorCannotRewriteItButCanWithdrawItForGood() throws Exception {
        takedowns.hide(answer);

        assertThat(api.call(bob, "PATCH", "/api/comments/" + answer, "{\"body\": \"Politely\"}").status()).isEqualTo(404);
        assertThat(api.call(bob, "DELETE", "/api/comments/" + answer, null).status()).isEqualTo(204);

        takedowns.restore(answer);

        assertThat(jdbc.sql("SELECT body = '' AND deleted_at IS NOT NULL AND hidden_at IS NULL FROM chapter_comment WHERE id = ?")
                .param(answer).query(Boolean.class).single()).isTrue();
    }

    @Test
    void aCommentItsAuthorWithdrewIsNeitherHiddenNorBroughtBack() throws Exception {
        api.call(bob, "DELETE", "/api/comments/" + answer, null);

        assertThat(takedowns.hide(answer)).isFalse();
        takedowns.restore(answer);

        assertThat(api.get(carol, thread).toString()).doesNotContain(String.valueOf(answer));
    }

    private Map<String, Long> unread() throws Exception {
        return Map.of("Alice", unread(alice), "Bob", unread(bob), "Carol", unread(carol));
    }

    private long unread(long member) throws Exception {
        long badge = api.get(member, "/api/social/notifications/unread-count").get("count").asLong();
        assertThat(api.get(member, "/api/notifications?unreadOnly=true").get("content").size()).isEqualTo((int) badge);

        return badge;
    }
}
