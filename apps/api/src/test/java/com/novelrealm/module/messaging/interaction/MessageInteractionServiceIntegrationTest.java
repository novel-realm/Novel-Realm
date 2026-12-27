package com.novelrealm.module.messaging.interaction;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.ApplicationEventMulticaster;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.transaction.event.TransactionalApplicationListener;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;
import com.novelrealm.module.messaging.stream.MessagingEvent;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
class MessageInteractionServiceIntegrationTest {

    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;

    private MessagingApiClient api;
    private Member alice;
    private Member bob;

    @BeforeEach
    void prepare() throws Exception {
        api = new MessagingApiClient(jdbc, tokens, port);
        alice = api.member("Alice");
        bob = api.member("Bob");
        api.follow(alice, bob);
        api.follow(bob, alice);
    }

    @AfterEach
    void clean() {
        api.clean();
    }

    @Test
    void theEditResponseBelongsToTheDeviceThatWroteIt(@Autowired ApplicationEventMulticaster events) throws Exception {
        long chat = api.open(alice, bob);
        long id = api.send(alice, chat, "Opening");
        String path = MessagingApiClient.CHATS + "/" + chat + "/messages/" + id;
        var second = new FutureTask<>(() -> api.call(alice, "PATCH", path, Map.of("text", "Second", "spoiler", true), 200));
        var listener = TransactionalApplicationListener.forPayload(event -> {
            if (event instanceof MessagingEvent change && change.kind() == MessagingEvent.EventKind.UPDATED
                    && Long.valueOf(id).equals(change.messageId())) {
                second.run();
            }
        });

        events.addApplicationListener(listener);

        try {
            var first = api.call(alice, "PATCH", path, Map.of("text", "First"), 200);

            assertThat(second.get(5, TimeUnit.SECONDS).get("text").asString()).isEqualTo("Second");
            assertThat(first.get("text").asString()).isEqualTo("First");
            assertThat(first.get("spoiler").asBoolean()).isFalse();
            assertThat(api.get(bob, path).get("text").asString()).isEqualTo("Second");
        } finally {
            events.removeApplicationListener(listener);
        }
    }

    @Test
    void closingTheAudienceStopsNewWordsOnOldMessagesButPreservesRetriesAndWithdrawal() throws Exception {
        long chat = api.open(alice, bob);
        String messages = MessagingApiClient.CHATS + "/" + chat + "/messages";
        var original = Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "Original");
        var sent = api.call(alice, "POST", messages, original, 201);
        String target = messages + "/" + sent.get("id").asLong();

        api.call(bob, "PATCH", "/api/messaging/settings", Map.of("whoCanWrite", "NOBODY"), 200);
        var refused = api.call(alice, "PATCH", target, Map.of("text", "New"), 403);

        assertThat(refused.get("code").asString()).isEqualTo("RECIPIENT_REFUSES_MESSAGES");
        assertThat(api.get(bob, target).get("text").asString()).isEqualTo("Original");
        assertThat(api.call(alice, "POST", messages, original, 201).get("id")).isEqualTo(sent.get("id"));
        api.call(alice, "DELETE", target + "/everyone", null, 204);
        assertThat(api.get(bob, target).get("removed").asBoolean()).isTrue();
    }

    @Test
    void onlyAMessageOfTheConversationCanBeHidden() throws Exception {
        String messages = MessagingApiClient.CHATS + "/" + api.open(alice, bob) + "/messages";
        long elsewhere = api.send(alice, api.open(alice, neighbor()), "Elsewhere");

        var refusal = api.call(alice, "DELETE", messages + "/0", null, 404);

        assertThat(refusal.get("code").asString()).isEqualTo("CONVERSATION_UNAVAILABLE");
        api.call(alice, "DELETE", messages + "/" + elsewhere, null, 404);
    }

    @Test
    void hidingAMessageTwiceIsNoFailure() throws Exception {
        long chat = api.open(alice, bob);
        String message = MessagingApiClient.CHATS + "/" + chat + "/messages/" + api.send(alice, chat, "Hello");

        api.call(alice, "DELETE", message, null, 204);
        api.call(alice, "DELETE", message, null, 204);

        assertThat(api.get(bob, message).get("text").asString()).isEqualTo("Hello");
    }

    @Test
    void aCaptionCanBeEditedMarkedAndClearedLongAfterTheGifWasSent() throws Exception {
        long chat = api.open(alice, bob);
        String messages = MessagingApiClient.CHATS + "/" + chat + "/messages";
        String gif = "https://media.klipy.com/book.gif";
        var send = Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", gif, "text", "First");
        long id = api.call(alice, "POST", messages, send, 201).get("id").asLong();
        String target = messages + "/" + id;
        jdbc.sql("UPDATE dm_message SET created_at = now() - interval '1 year' WHERE id = ?").param(id).update();

        var edit = Map.of("text", "Look @" + bob.name(), "spoiler", true, "mentionedUserIds", List.of(bob.id()));
        var marked = api.call(alice, "PATCH", target, edit, 200);
        var retry = api.call(alice, "POST", messages, send, 201);
        var again = api.call(alice, "PATCH", target, edit, 200);

        assertThat(marked.get("editedAt").isString()).isTrue();
        assertThat(marked.get("gifUrl").asString()).isEqualTo(gif);
        assertThat(marked.get("spoiler").asBoolean()).isTrue();
        assertThat(marked.at("/mentions/0/id").asLong()).isEqualTo(bob.id());
        assertThat(retry).isEqualTo(marked);
        assertThat(again).isEqualTo(marked);

        var empty = api.call(alice, "PATCH", target, Map.of("text", ""), 200);
        assertThat(empty.get("text").isNull()).isTrue();
        assertThat(empty.get("mentions").isEmpty()).isTrue();
        assertThat(empty.get("spoiler").asBoolean()).isTrue();
        assertThat(empty.get("gifUrl").asString()).isEqualTo(gif);

        var open = api.call(alice, "PATCH", target, Map.of("text", "", "spoiler", false), 200);
        assertThat(open.get("spoiler").asBoolean()).isFalse();
        api.call(bob, "PATCH", target, edit, 404);
        api.call(alice, "DELETE", target + "/everyone", null, 204);
        api.call(alice, "PATCH", target, edit, 409);
    }

    @Test
    void keepingFiveMentionsInAnEditedCaptionLeavesANewNameAsPlainText() throws Exception {
        long chat = api.open(alice, bob);
        String messages = MessagingApiClient.CHATS + "/" + chat + "/messages";
        var members = List.of(bob, neighbor(), neighbor(), neighbor(), neighbor());
        String caption = members.stream().map(member -> "@" + member.name()).collect(Collectors.joining(" "));
        var send = Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", "https://media.klipy.com/book.gif",
                "text", caption, "mentionedUserIds", members.stream().map(Member::id).toList());
        var sent = api.call(alice, "POST", messages, send, 201);
        var sixth = neighbor();
        String revised = caption + " @" + sixth.name();

        var edit = api.call(alice, "PATCH", messages + "/" + sent.get("id").asLong(),
                Map.of("text", revised, "mentionedUserIds", List.of(sixth.id())), 200);

        assertThat(edit.get("text").asString()).isEqualTo(revised);
        assertThat(edit.get("mentions").size()).isEqualTo(5);
        assertThat(edit.get("mentions")).isEqualTo(sent.get("mentions"));
    }

    @Test
    void aTextStillNeedsWordsAndAnOldEditKeepsTheMark() throws Exception {
        long chat = api.open(alice, bob);
        String target = MessagingApiClient.CHATS + "/" + chat + "/messages/" + api.send(alice, chat, "Opening");
        jdbc.sql("UPDATE dm_message SET created_at = now() - interval '1 year' WHERE conversation_id = ?").param(chat).update();

        var marked = api.call(alice, "PATCH", target, Map.of("text", "Opening", "spoiler", true), 200);
        var changed = api.call(alice, "PATCH", target, Map.of("text", "Ending"), 200);

        assertThat(marked.get("editedAt").isString()).isTrue();
        assertThat(changed.get("spoiler").asBoolean()).isTrue();
        assertThat(changed.get("text").asString()).isEqualTo("Ending");
        api.call(alice, "PATCH", target, Map.of("text", "  "), 400);
    }

    private Member neighbor() throws Exception {
        Member neighbor = api.member("Neighbor");
        api.follow(neighbor, alice);

        return neighbor;
    }
}
