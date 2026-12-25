package com.novelrealm.module.messaging.takedown;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.jspecify.annotations.Nullable;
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
import com.novelrealm.module.messaging.stream.MessagingEvent;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
@RecordApplicationEvents
@Transactional
class DirectMessageTakedownServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private EntityManager entities;
    @Autowired private ApplicationEvents events;
    @Autowired private DirectMessageTakedownService takedowns;

    private MemberApi api;
    private long sender;
    private long recipient;
    private String messages;
    private long message;
    private long answer;

    @BeforeEach
    void talk() throws Exception {
        var rows = new Rows(jdbc);
        api = new MemberApi(mvc, jdbc, entities);
        sender = rows.member("Sender", 30);
        recipient = rows.member("Recipient", 30);
        api.acceptTerms(sender);
        api.acceptTerms(recipient);
        api.call(recipient, "PUT", "/api/me/following/" + sender, null);
        messages = "/api/messaging/conversations/" + api.call(sender, "POST", "/api/messaging/conversations",
                "{\"memberId\": %d}".formatted(recipient)).json().get("id").asLong() + "/messages";
        message = send(sender, "Shut up @Recipient", null);
        answer = send(recipient, "Why?", message);
        api.call(recipient, "PUT", messages + "/" + message + "/reaction", "{\"emoji\": \"😢\"}");
    }

    @Test
    void aRemovedMessageShowsNothingOfItselfUntilItIsRestored() throws Exception {
        var before = api.get(recipient, messages);
        assertThat(before.toString()).contains("Shut up", "😢");
        assertThat(reactionNotices()).isOne();

        assertThat(takedowns.hide(message)).isTrue();

        for (long member : new long[] {sender, recipient}) {
            var page = api.get(member, messages).toString();

            assertThat(page).doesNotContain("Shut up", "😢").contains("Why?");
        }

        assertThat(api.get(recipient, messages + "/" + message).get("removed").asBoolean()).isTrue();
        assertThat(reactionNotices()).isZero();
        assertThat(events.stream(MessagingEvent.class).filter(event -> Long.valueOf(message).equals(event.messageId()))
                .map(MessagingEvent::recipient)).contains(sender, recipient);
        assertThat(takedowns.hide(message)).as("nothing left to remove").isFalse();

        takedowns.restore(message);

        assertThat(api.get(recipient, messages)).isEqualTo(before);
        assertThat(reactionNotices()).isOne();
    }

    @Test
    void whatItsSenderWithdrawsNeverComesBackWhoeverRemovedItFirst() throws Exception {
        takedowns.hide(message);
        withdraw(sender, message);
        withdraw(recipient, answer);

        assertThat(takedowns.hide(answer)).isFalse();
        takedowns.restore(message);
        takedowns.restore(answer);

        assertThat(jdbc.sql("SELECT count(*) FROM dm_message WHERE id IN (?, ?) AND removed_at IS NOT NULL AND body IS NULL")
                .params(message, answer).query(Long.class).single()).isEqualTo(2);
    }

    private void withdraw(long member, long id) throws Exception {
        assertThat(api.call(member, "DELETE", messages + "/" + id + "/everyone", null).status()).isEqualTo(204);
    }

    private long reactionNotices() throws Exception {
        return api.get(sender, "/api/social/notifications").get("items").valueStream()
                .filter(notice -> notice.get("kind").asString().equals("DM_REACTION")).count();
    }

    private long send(long member, String text, @Nullable Long repliedTo) throws Exception {
        var answered = api.call(member, "POST", messages, """
                {"clientId": "%s", "kind": "TEXT", "text": "%s", "replyToId": %s}
                """.formatted(UUID.randomUUID(), text, repliedTo));
        assertThat(answered.status()).as(answered.body()).isEqualTo(201);

        return answered.json().get("id").asLong();
    }
}
