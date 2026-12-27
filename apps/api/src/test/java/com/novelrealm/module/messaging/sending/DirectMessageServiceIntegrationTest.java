package com.novelrealm.module.messaging.sending;

import static com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.CHATS;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import tools.jackson.databind.JsonNode;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;
import com.novelrealm.module.messaging.delivery.MessagingPushService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
class DirectMessageServiceIntegrationTest {

    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;
    @Autowired private MessagingPushService pushes;

    private MessagingApiClient api;
    private Member sender;
    private Member reader;
    private long chat;
    private String messages;

    @BeforeEach
    void prepare() throws Exception {
        api = new MessagingApiClient(jdbc, tokens, port);
        sender = api.member("Sender");
        reader = api.member("Reader");
        api.follow(reader, sender);
        chat = api.open(sender, reader);
        messages = CHATS + "/" + chat + "/messages";
    }

    @AfterEach
    void clean() {
        api.clean();
    }

    @Test
    void retriesKeepTheOriginalFingerprintUnlessTheMarkOrTheWordsChange() throws Exception {
        UUID key = UUID.randomUUID();
        String url = "https://media.klipy.com/book.gif";
        var old = Map.of("clientId", key, "kind", "GIF", "gifUrl", url);
        var sent = api.call(sender, "POST", messages, old, 201);

        var retry = api.call(sender, "POST", messages, Map.of("clientId", key, "kind", "GIF", "gifUrl", url,
                "spoiler", false, "gifWidth", 320), 201);
        var changed = api.call(sender, "POST", messages, Map.of("clientId", key, "kind", "GIF", "gifUrl", url,
                "spoiler", true), 409);

        assertThat(retry).isEqualTo(sent);
        assertThat(changed.get("code").asString()).isEqualTo("MESSAGE_KEY_REUSED");
        api.call(sender, "POST", messages, Map.of("clientId", key, "kind", "GIF", "gifUrl", url, "text", "New"), 409);
    }

    @Test
    void aGifReceivedWithBodyMatchesARetryAndEditsUsingTheClientsTextField() throws Exception {
        UUID key = UUID.randomUUID();
        String url = "https://media.klipy.com/book.gif";
        var sent = api.call(sender, "POST", messages, Map.of("clientId", key, "kind", "GIF", "gifUrl", url, "body", "Look"), 201);
        var retry = api.call(sender, "POST", messages, Map.of("clientId", key, "kind", "GIF", "gifUrl", url, "text", "Look"), 201);

        assertThat(sent.get("text").asString()).isEqualTo("Look");
        assertThat(retry).isEqualTo(sent);
        var edit = api.call(sender, "PATCH", messages + "/" + sent.get("id").asLong(), Map.of("text", "Later"), 200);
        assertThat(edit.get("text").asString()).isEqualTo("Later");
    }

    @Test
    void aRequestCanCarryOneCardWithWordsAndMentions() throws Exception {
        Member marc = api.member("Marc");
        String request = CHATS + "/" + api.open(sender, marc) + "/messages";
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", "https://media.klipy.com/book.gif",
                "text", "Hello @" + marc.name(), "mentionedUserIds", List.of(marc.id()));
        var sent = api.call(sender, "POST", request, body, 201);

        assertThat(sent.at("/mentions/0/handle").asString()).isEqualTo(marc.name());
        assertThat(api.call(sender, "POST", request, body, 201)).isEqualTo(sent);
        assertThat(api.get(marc, request).get("items").size()).isOne();
        assertThat(api.get(marc, CHATS + "/alerts").at("/items/0/messages/0/previewKind").asString())
                .isEqualTo("REQUEST");
        var next = api.call(sender, "POST", request, Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "More"), 409);
        assertThat(next.get("code").asString()).isEqualTo("REQUEST_NOT_ACCEPTED");
    }

    @Test
    void anEditProtectsTheCaptionMentionsAndGifEverywhereExceptTheOpenConversation() throws Exception {
        String text = "Dénouement @" + reader.name();
        String gif = "https://media.klipy.com/finale.gif";
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", gif,
                "text", text, "mentionedUserIds", List.of(reader.id()));
        long id = api.call(sender, "POST", messages, body, 201).get("id").asLong();
        var event = new DirectPushEvent(reader.id(), chat, id);

        assertThat(api.get(reader, CHATS + "?q=DENOUEMENT").at("/items/0/lastMessage/text").asString()).isEqualTo(text);
        assertThat(pushes.payload(event).orElseThrow()).containsEntry("preview", text).containsEntry("previewKind", "TEXT");
        assertThat(api.get(reader, CHATS + "/alerts").at("/items/0/messages/0/preview").asString()).isEqualTo(text);

        api.call(sender, "PATCH", messages + "/" + id, Map.of("text", text, "spoiler", true), 200);
        var history = api.get(reader, messages).at("/items/0");
        var line = api.get(reader, CHATS).at("/items/0/lastMessage");
        var alert = api.get(reader, CHATS + "/alerts").at("/items/0/messages/0");

        assertThat(history.get("spoiler").asBoolean()).isTrue();
        assertThat(history.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(history.get("text").asString()).isEqualTo(text);
        assertThat(history.get("gifUrl").asString()).isEqualTo(gif);
        assertThat(history.at("/mentions/0/id").asLong()).isEqualTo(reader.id());
        assertThat(line.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(line.get("text").isNull()).isTrue();
        assertThat(line.get("mentions").isEmpty()).isTrue();
        assertThat(line.toString()).doesNotContain("finale");
        assertThat(alert.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(alert.get("previewKind").asString()).isEqualTo("HIDDEN");
        assertThat(pushes.payload(event).orElseThrow()).containsEntry("spoilerHidden", "true").doesNotContainValue(text);
        assertThat(api.get(reader, CHATS + "?q=denouement").get("items").isEmpty()).isTrue();
        assertThat(api.get(sender, CHATS + "?q=denouement").at("/items/0/lastMessage/text").asString()).isEqualTo(text);
    }

    @Test
    void aReplyReadsTheCurrentWordsEvenOffPageAndNeverInheritsOrRevealsTheRootMark() throws Exception {
        String text = "The figure in red";
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", "https://media.klipy.com/book.gif", "text", text);
        long root = api.call(sender, "POST", messages, body, 201).get("id").asLong();
        var answer = Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "Who?", "replyToId", root);
        var sent = api.call(reader, "POST", messages, answer, 201);
        String reply = messages + "/" + sent.get("id").asLong();

        assertThat(sent.at("/reply/excerpt").asString()).isEqualTo(text);
        api.call(sender, "PATCH", messages + "/" + root, Map.of("text", text, "spoiler", true), 200);

        var latest = api.get(reader, messages + "?limit=1").at("/items/0");
        assertThat(latest.get("text").asString()).isEqualTo("Who?");
        assertThat(latest.get("spoiler").asBoolean()).isFalse();
        assertThat(latest.at("/reply/spoilerHidden").asBoolean()).isTrue();
        assertThat(latest.at("/reply/excerpt").isNull()).isTrue();
        assertThat(api.get(reader, reply + "?reveal=true").at("/reply/excerpt").isNull()).isTrue();

        api.call(sender, "PATCH", messages + "/" + root, Map.of("text", "Corrected", "spoiler", false), 200);
        assertThat(api.get(reader, reply).at("/reply/excerpt").asString()).isEqualTo("Corrected");
        assertThat(api.get(reader, CHATS + "?q=corrected").get("items").size()).isOne();
        api.call(reader, "DELETE", messages + "/" + root, null, 204);
        assertThat(api.get(reader, CHATS + "?q=corrected").get("items").isEmpty()).isTrue();
        assertThat(api.get(reader, reply).get("reply").isNull()).isTrue();
    }

    @Test
    void aMarkedTextStaysInHistoryButOutOfRepliesAndTheMailbox() throws Exception {
        var body = Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "The ending", "spoiler", true);
        long id = api.call(sender, "POST", messages, body, 201).get("id").asLong();

        assertThat(api.get(reader, messages + "/" + id).get("text").asString()).isEqualTo("The ending");
        assertThat(api.get(reader, CHATS).at("/items/0/lastMessage/text").isNull()).isTrue();
        assertThat(api.get(reader, CHATS + "/alerts").toString()).doesNotContain("The ending");
        assertThat(replyTo(id).at("/reply/spoilerHidden").asBoolean()).isTrue();
    }

    private JsonNode replyTo(long root) throws Exception {
        return api.call(reader, "POST", messages, Map.of("clientId", UUID.randomUUID(), "kind", "TEXT",
                "text", "What?", "replyToId", root), 201);
    }
}
