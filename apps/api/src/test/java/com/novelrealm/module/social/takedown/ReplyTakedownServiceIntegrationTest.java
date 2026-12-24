package com.novelrealm.module.social.takedown;

import static org.assertj.core.api.Assertions.assertThat;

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

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
@RecordApplicationEvents
@Transactional
class ReplyTakedownServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private EntityManager entities;
    @Autowired private ApplicationEvents events;
    @Autowired private ReplyTakedownService takedowns;

    private MemberApi api;
    private long author;
    private long replier;
    private String post;
    private long reply;

    @BeforeEach
    void reply() throws Exception {
        var rows = new Rows(jdbc);
        api = new MemberApi(mvc, jdbc, entities);
        author = rows.member("Author", 30);
        replier = rows.member("Replier", 30);
        api.acceptTerms(replier);
        post = "/api/social/posts/" + jdbc.sql("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Hello') RETURNING id")
                .param(author).query(Long.class).single();
        reply = api.call(replier, "POST", post + "/replies", "{\"body\": \"Shut up\"}").json().get("id").asLong();
    }

    @Test
    void aHiddenReplyIsReadByItsAuthorAloneUntilItIsRestored() throws Exception {
        assertThat(shownTo(author)).isEqualTo(new Shown(1, 1, 1));

        assertThat(takedowns.hide(reply)).isTrue();

        assertThat(shownTo(author)).isEqualTo(new Shown(0, 0, 0));
        assertThat(shownTo(replier)).isEqualTo(new Shown(1, 1, 0));
        assertThat(events.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId)).containsExactly(author);
        assertThat(takedowns.hide(reply)).as("nothing left to hide").isFalse();

        takedowns.restore(reply);

        assertThat(shownTo(author)).isEqualTo(new Shown(1, 1, 1));
    }

    @Test
    void aReplyItsAuthorRemovesWhileHiddenNeverComesBack() throws Exception {
        takedowns.hide(reply);

        assertThat(api.call(replier, "DELETE", post + "/replies/" + reply, null).status()).isEqualTo(204);
        takedowns.restore(reply);

        assertThat(shownTo(author)).isEqualTo(new Shown(0, 0, 0));
    }

    private Shown shownTo(long viewer) throws Exception {
        return new Shown(api.get(viewer, post + "/replies").get("items").size(),
                api.get(viewer, post).get("replyCount").asInt(),
                api.get(viewer, "/api/social/notifications/unread-count").get("count").asInt());
    }

    private record Shown(int replies, int count, int unread) {}
}
