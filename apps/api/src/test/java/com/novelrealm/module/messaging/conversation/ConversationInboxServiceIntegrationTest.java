package com.novelrealm.module.messaging.conversation;

import static com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.CHATS;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
public class ConversationInboxServiceIntegrationTest {

    private static final String UNREAD = "/api/messaging/unread";
    private static final String ALERTS = "/api/messaging/conversations/alerts";

    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private ConversationInboxService inbox;
    @Autowired private JwtEncoder tokens;

    private MessagingApiClient api;
    private Member alice;

    @BeforeEach
    void prepare() {
        api = new MessagingApiClient(jdbc, tokens, port);
        alice = api.member("Alice");
    }

    @AfterEach
    void clean() {
        api.clean();
    }

    @Test
    void unreadCountsLeaveMutedOutSplitArchivesAndCountRequestsOnce() throws Exception {
        long muted = activeFrom(api.member("Muted"), "Un");
        api.call(alice, "PATCH", CHATS + "/" + muted, Map.of("muted", true), 200);
        long archived = activeFrom(api.member("Archived"), "Deux");
        api.call(alice, "PATCH", CHATS + "/" + archived, Map.of("archived", true), 200);
        activeFrom(api.member("Plain"), "Trois");
        Member kenji = api.member("Kenji");
        long longer = api.open(kenji, alice);
        api.send(kenji, longer, "Bonjour");
        insertMessage(longer, kenji.id(), "Encore");
        Member arthur = api.member("Arthur");
        api.send(arthur, api.open(arthur, alice), "Salut");

        var unread = api.get(alice, UNREAD);

        assertThat(unread.get("unreadConversationCount").asLong()).isEqualTo(3);
        assertThat(unread.get("archivedCount").asLong()).isEqualTo(1);
        assertThat(unread.get("requestCount").asLong()).isEqualTo(2);
        assertThat(unread.get("requestUnreadCount").asLong()).isEqualTo(3);
    }

    @Test
    void deletingHidesTheConversationForTheViewerUntilANewMessage() throws Exception {
        Member bob = api.member("Bob");
        long chat = activeFrom(bob, "Avant");
        String thread = CHATS + "/" + chat;
        api.call(alice, "PATCH", thread, Map.of("pinned", true), 200);

        api.call(alice, "DELETE", thread, null, 204);

        assertThat(api.get(alice, CHATS).get("items").size()).isZero();
        assertThat(api.get(alice, thread + "/messages").get("items").size()).isZero();
        assertThat(api.get(alice, UNREAD).get("unreadCount").asLong()).isZero();
        assertThat(api.get(alice, thread).get("pinned").asBoolean()).isFalse();
        assertThat(api.get(bob, thread + "/messages").get("items").size()).isEqualTo(1);

        api.send(bob, chat, "Après");

        assertThat(api.get(alice, CHATS).at("/items/0/id").asLong()).isEqualTo(chat);
        assertThat(api.get(alice, thread + "/messages").at("/items/0/text").asString()).isEqualTo("Après");
        assertThat(api.get(alice, thread + "/messages").get("items").size()).isEqualTo(1);
    }

    @Test
    void anIncomingRequestIsRefusedRatherThanDeleted() throws Exception {
        Member bob = api.member("Bob");
        long chat = api.open(bob, alice);
        api.send(bob, chat, "Bonjour");

        api.call(alice, "DELETE", CHATS + "/" + chat, null, 409);
    }

    @Test
    void theOnlyMessageOfARequestIsNeitherHiddenNorLeftInTheCountOnceItIs() throws Exception {
        Member bob = api.member("Bob");
        long chat = api.open(bob, alice);
        long message = api.send(bob, chat, "Bonjour");

        api.call(alice, "DELETE", CHATS + "/" + chat + "/messages/" + message, null, 409);

        assertThat(api.get(alice, CHATS + "?filter=requests").at("/items/0/id").asLong()).isEqualTo(chat);

        jdbc.sql("INSERT INTO dm_hidden(message_id, user_id) VALUES (?, ?)").params(message, alice.id()).update();

        assertThat(api.get(alice, CHATS + "?filter=requests").get("items").size()).isZero();
        assertThat(api.get(alice, UNREAD).get("requestCount").asLong()).isZero();
    }

    @Test
    void aMessageBringsAnArchivedConversationBackToTheListTheEnvelopeAndTheAlerts() throws Exception {
        Member bob = api.member("Bob");
        long chat = activeFrom(bob, "Avant");
        api.call(alice, "PATCH", CHATS + "/" + chat, Map.of("archived", true), 200);
        assertThat(api.get(alice, ALERTS).get("items").size()).isZero();

        api.send(bob, chat, "Après");

        assertThat(api.get(alice, CHATS).at("/items/0/id").asLong()).isEqualTo(chat);
        assertThat(api.get(alice, UNREAD).get("unreadConversationCount").asLong()).isEqualTo(1);
        assertThat(api.get(alice, UNREAD).get("archivedCount").asLong()).isZero();
        assertThat(api.get(alice, ALERTS).at("/items/0/conversationId").asLong()).isEqualTo(chat);
    }

    @Test
    void aMutedArchivedConversationStaysArchivedAndSilent() throws Exception {
        Member bob = api.member("Bob");
        long chat = activeFrom(bob, "Avant");
        api.call(alice, "PATCH", CHATS + "/" + chat, Map.of("archived", true, "muted", true), 200);

        api.send(bob, chat, "Après");

        assertThat(api.get(alice, CHATS).get("items").size()).isZero();
        assertThat(api.get(alice, CHATS + "?filter=archived").at("/items/0/id").asLong()).isEqualTo(chat);
        assertThat(api.get(alice, UNREAD).get("unreadConversationCount").asLong()).isZero();
        assertThat(api.get(alice, ALERTS).get("items").size()).isZero();
    }

    @Test
    void theUnreadFilterListsTheUnreadConversationsOfTheInboxAlone() throws Exception {
        long muted = activeFrom(api.member("Muted"), "Un");
        api.call(alice, "PATCH", CHATS + "/" + muted, Map.of("muted", true), 200);
        long archived = activeFrom(api.member("Archived"), "Deux");
        api.call(alice, "PATCH", CHATS + "/" + archived, Map.of("archived", true), 200);
        Member reader = api.member("Read");
        long read = activeFrom(reader, "Trois");
        long last = api.get(alice, CHATS + "/" + read).at("/lastMessage/id").asLong();
        api.call(alice, "PUT", CHATS + "/" + read + "/read", Map.of("messageId", last), 204);
        long plain = activeFrom(api.member("Plain"), "Quatre");
        Member stranger = api.member("Stranger");
        api.send(stranger, api.open(stranger, alice), "Cinq");

        var first = api.get(alice, CHATS + "?filter=unread&limit=1");
        var second = api.get(alice, CHATS + "?filter=unread&limit=1&cursor=" + first.get("nextCursor").asString());

        assertThat(first.at("/items/0/id").asLong()).isEqualTo(plain);
        assertThat(second.at("/items/0/id").asLong()).isEqualTo(muted);
        assertThat(second.get("nextCursor").isNull()).isTrue();
    }

    @Test
    @Transactional
    void reusedInboxPlansFoldEachSearchTermIndependently() {
        var bob = api.member("Bob");
        long chat = activeChat(bob);
        insertMessage(chat, bob.id(), "First chapter");
        jdbc.sql("SET LOCAL plan_cache_mode = force_generic_plan").update();

        assertThat(inbox.list(alice.id(), "inbox", "CHÁPTER", null, 10).items()).hasSize(1);
        assertThat(inbox.list(alice.id(), "inbox", "Second", null, 10).items()).isEmpty();
    }

    @Test
    @Transactional
    void unreadStartsAtTheReadMarkerEvenInALongConversation() {
        var bob = api.member("Bob");
        long chat = activeChat(bob);
        jdbc.sql("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, body)
                SELECT ?, ?, gen_random_uuid(), repeat('0', 64), 'TEXT', 'Old' FROM generate_series(1, 10000)
                """).params(chat, bob.id()).update();
        jdbc.sql("UPDATE dm_member SET read_id = (SELECT max(id) FROM dm_message) WHERE user_id = ?").param(alice.id()).update();
        insertMessage(chat, bob.id(), "Résumé");
        jdbc.sql("ANALYZE dm_message").update();

        long before = messagesRead();
        assertThat(inbox.list(alice.id(), "unread", "", null, 10).items()).hasSize(1);
        assertThat(messagesRead() - before).isLessThan(1000L);
    }

    private long activeChat(Member bob) {
        long chat = jdbc.sql("""
                INSERT INTO dm_conversation(direct_low, direct_high, first_sender, started_at)
                VALUES (?, ?, ?, now()) RETURNING id
                """).params(alice.id(), bob.id(), bob.id()).query(Long.class).single();
        jdbc.sql("INSERT INTO dm_member(conversation_id, user_id) VALUES (?, ?), (?, ?)")
                .params(chat, alice.id(), chat, bob.id()).update();

        return chat;
    }

    private long messagesRead() {
        return jdbc.sql("SELECT seq_tup_read + idx_tup_fetch FROM pg_stat_xact_user_tables WHERE relname = 'dm_message'")
                .query(Long.class).single();
    }

    @Test
    void searchTreatsPlainAndDecomposedMessageTextAlikeAndKeepsWildcardsLiteral() throws Exception {
        long plain = activeFrom(api.member("Reader"), "RESUME 10%");
        long accented = activeFrom(api.member("Writer"), "Re\u0301sumé 10%");
        activeFrom(api.member("Editor"), "Resume 100");

        var found = api.get(alice, CHATS + "?q=resume%2010%25").get("items");

        assertThat(found).hasSize(2);
        assertThat(found.at("/0/id").asLong()).isEqualTo(accented);
        assertThat(found.at("/1/id").asLong()).isEqualTo(plain);
    }

    @Test
    void aSearchFindsAConversationWithoutItsAccentsAndGoesOnPastItsFirstPage() throws Exception {
        long older = activeFrom(api.member("Théo"), "Un");
        activeFrom(api.member("Bob"), "Deux");
        long newer = activeFrom(api.member("théodore"), "Trois");

        var first = api.get(alice, CHATS + "?q=THEO&limit=1");
        var second = api.get(alice, CHATS + "?q=THEO&limit=1&cursor=" + first.get("nextCursor").asString());

        assertThat(first.at("/items/0/id").asLong()).isEqualTo(newer);
        assertThat(second.at("/items/0/id").asLong()).isEqualTo(older);
        assertThat(second.get("nextCursor").isNull()).isTrue();
    }

    @Test
    void turningReadReceiptsOffHidesSeenOnTheViewersOwnMessages() throws Exception {
        Member bob = api.member("Bob");
        api.follow(bob, alice);
        long chat = api.open(alice, bob);
        long message = api.send(alice, chat, "Lu ?");
        api.call(bob, "PUT", CHATS + "/" + chat + "/read", Map.of("messageId", message), 204);
        String own = CHATS + "/" + chat + "/messages/" + message;
        assertThat(api.get(alice, own).get("status").asString()).isEqualTo("SEEN");

        api.call(alice, "PATCH", "/api/messaging/settings", Map.of("readReceipts", false), 200);

        assertThat(api.get(alice, own).get("status").asString()).isEqualTo("DELIVERED");
    }

    private long activeFrom(Member sender, String text) throws Exception {
        api.follow(alice, sender);
        long chat = api.open(sender, alice);
        api.send(sender, chat, text);

        return chat;
    }

    private void insertMessage(long chat, long sender, String text) {
        jdbc.sql("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, body)
                VALUES (?, ?, ?, repeat('0', 64), 'TEXT', ?)
                """).params(chat, sender, UUID.randomUUID(), text).update();
    }

    /**
     * Members made for one test, and the calls they make to the messaging API of the running server; the other
     * integration tests of messaging share it.
     */
    public static final class MessagingApiClient {

        public static final String CHATS = "/api/messaging/conversations";
        private static final JsonMapper JSON = JsonMapper.shared();

        private final HttpClient http = HttpClient.newHttpClient();
        private final List<Long> users = new ArrayList<>();
        private final JdbcClient jdbc;
        private final JwtEncoder tokens;
        private final int port;

        public MessagingApiClient(JdbcClient jdbc, JwtEncoder tokens, int port) {
            this.jdbc = jdbc;
            this.tokens = tokens;
            this.port = port;
        }

        public Member member(String name) {
            String pseudo = name + UUID.randomUUID().toString().substring(0, 8);
            String email = pseudo + "@example.test";
            long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                    .params(pseudo, email).query(Long.class).single();
            users.add(id);
            jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(id).update();
            var claims = JwtClaimsSet.builder().subject(email).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
            String token = tokens.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

            return new Member(id, pseudo, token);
        }

        public void clean() {
            jdbc.sql("DELETE FROM users WHERE id IN (:users)").param("users", users).update();
        }

        public void follow(Member follower, Member followed) throws Exception {
            call(follower, "PUT", "/api/me/following/" + followed.id(), null, 200);
        }

        public long open(Member sender, Member recipient) throws Exception {
            return call(sender, "POST", CHATS, Map.of("memberId", recipient.id()), 200).get("id").asLong();
        }

        public long send(Member sender, long chat, String text) throws Exception {
            var body = Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", text);

            return call(sender, "POST", CHATS + "/" + chat + "/messages", body, 201).get("id").asLong();
        }

        public JsonNode get(Member member, String uri) throws Exception {
            return call(member, "GET", uri, null, 200);
        }

        public JsonNode call(Member member, String method, String path, @Nullable Object data, int expected)
                throws Exception {
            var body = data == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(data));
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + member.token()).header("Content-Type", "application/json").method(method, body).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(expected);

            return response.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(response.body());
        }

        public record Member(long id, String name, String token) {}
    }
}
