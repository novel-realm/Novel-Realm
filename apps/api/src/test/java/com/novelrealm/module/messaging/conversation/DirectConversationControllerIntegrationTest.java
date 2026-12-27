package com.novelrealm.module.messaging.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;
import com.novelrealm.module.messaging.delivery.MessagingPushService;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "app.community.limits.request=10")
@Import(PostgresContainerConfiguration.class)
class DirectConversationControllerIntegrationTest {

    private static final String CHATS = "/api/messaging/conversations";
    private static final String ALERTS = CHATS + "/alerts";
    private static final String UNREAD = "/api/messaging/unread";
    private static final String SETTINGS = "/api/messaging/settings";
    private static final String PRIVACY = "/api/me/social-preferences";
    private static final String FOLLOWS = "/api/me/following/";
    private static final String BLOCKS = "/api/me/blocks/";
    private static final JsonMapper JSON = JsonMapper.shared();

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<Long> users = new ArrayList<>();
    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;
    @Autowired private MessagingPushService push;

    private Member alice;
    private Member bob;

    @BeforeEach
    void prepare() {
        alice = member("Alice");
        bob = member("Bob");
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM users WHERE id IN (:users)").param("users", users).update();
    }

    @Test
    void memberReportsAndMutesAreIndependentOfMessageAlertsAndConversationMutes() throws Exception {
        long chat = active();
        String mute = "/api/me/mutes/" + alice.id();
        put(bob, mute, null);
        call(bob, "POST", "/api/members/" + alice.id() + "/reports", Map.of("reasonCode", "SPAM"), 204);
        long first = send(alice, chat, "Still allowed");
        assertThat(get(bob, ALERTS).at("/items/0/messages/0/messageId").asLong()).isEqualTo(first);
        assertThat(push.payload(new DirectPushEvent(bob.id(), chat, first))).isPresent();

        patch(bob, CHATS + "/" + chat, Map.of("muted", true));
        call(bob, "DELETE", mute, null, 204);
        long second = send(alice, chat, "Quiet");
        assertThat(get(bob, ALERTS).get("items").size()).isZero();
        assertThat(push.payload(new DirectPushEvent(bob.id(), chat, second))).isEmpty();
        assertThat(get(bob, CHATS + "/" + chat).get("unreadCount").asLong()).isEqualTo(2);
    }

    @Test
    void aSocialMuteInEitherDirectionKeepsDirectMentionsAvailableWhenSendingAndEditing() throws Exception {
        long chat = active();
        String messages = CHATS + "/" + chat + "/messages";
        put(bob, "/api/me/mutes/" + alice.id(), null);
        var text = Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "Hello @" + bob.name(),
                "mentionedUserIds", List.of(bob.id()));
        var sent = call(alice, "POST", messages, text, 201);
        assertThat(sent.at("/mentions/0/id").asLong()).isEqualTo(bob.id());

        String reply = messages + "/" + send(bob, chat, "Hello");
        patch(bob, reply, Map.of("text", "Hello @" + alice.name(), "mentionedUserIds", List.of(alice.id())));

        assertThat(get(bob, reply).at("/mentions/0/id").asLong()).isEqualTo(alice.id());
        assertThat(get(alice, reply).at("/mentions/0/id").asLong()).isEqualTo(alice.id());
    }

    @Test
    void missedDirectAlertsContainOnlyVisibleMessagesAndRespectPreviewSettings() throws Exception {
        long chat = active();
        long first = send(alice, chat, "First");
        long second = send(alice, chat, "Second");

        assertThat(get(alice, ALERTS).get("items").size()).isZero();
        var alerts = get(bob, ALERTS);
        assertThat(alerts.at("/items/0/messages/0/messageId").asLong()).isEqualTo(first);
        assertThat(alerts.at("/items/0/messages/1/messageId").asLong()).isEqualTo(second);
        assertThat(get(bob, ALERTS + "?after=" + chat).get("items").size()).isZero();

        patch(bob, SETTINGS, Map.of("pushPreviews", false));
        var hidden = get(bob, ALERTS);
        assertThat(hidden.at("/items/0/messages/1/previewKind").asString()).isEqualTo("HIDDEN");
        assertThat(hidden.toString()).doesNotContain("First", "Second");
        patch(bob, CHATS + "/" + chat, Map.of("muted", true));
        assertThat(get(bob, ALERTS).get("items").size()).isZero();
        send(alice, chat, "Muted");
        patch(bob, CHATS + "/" + chat, Map.of("muted", false));
        assertThat(get(bob, ALERTS).get("items").size()).isZero();
        long fresh = send(alice, chat, "Fresh");
        patch(bob, CHATS + "/" + chat, Map.of("muted", false));
        var after = get(bob, ALERTS).at("/items/0/messages");
        assertThat(after.size()).isOne();
        assertThat(after.get(0).get("messageId").asLong()).isEqualTo(fresh);
        assertThat(get(bob, CHATS + "/" + chat).get("unreadCount").asLong()).isEqualTo(4);
    }

    @Test
    void directAlertsPageByConversationAndKeepEachLatestFiveMessagesInOrder() throws Exception {
        var chats = new ArrayList<Long>();
        long start = Instant.now().getEpochSecond() - 10;

        for (int i = 0; i < 26; i++) {
            chats.add(unreadConversation(member("Sender" + i), start));
        }

        var first = get(bob, ALERTS);
        assertThat(first.get("items").size()).isEqualTo(25);
        String cursor = first.get("nextCursor").asString();
        assertThat(cursor).isEqualTo(chats.get(24).toString());
        var last = get(bob, ALERTS + "?after=" + cursor);
        assertThat(last.get("items").size()).isOne();
        assertThat(last.get("nextCursor").isNull()).isTrue();

        for (int index = 0; index < chats.size(); index++) {
            var item = index < 25 ? first.get("items").get(index) : last.at("/items/0");
            assertThat(item.get("conversationId").asLong()).isEqualTo(chats.get(index));
            var messages = item.get("messages");
            assertThat(messages.size()).isEqualTo(5);

            for (int i = 0; i < 5; i++) {
                assertThat(messages.get(i).get("preview").asString()).isEqualTo("Message " + (i + 2));
                assertThat(messages.get(i).get("sentAt").asLong()).isEqualTo((start + i + 2) * 1000);
            }
        }
    }

    @Test
    void hidingAnUnreadMessageRemovesOnlyItsPreviewForThatReader() throws Exception {
        long chat = active();
        long first = send(alice, chat, "Keep");
        long second = send(alice, chat, "Hide");
        String url = CHATS + "/" + chat + "/messages/" + second;

        call(alice, "DELETE", url, null, 204);
        assertThat(get(bob, ALERTS).at("/items/0/messages").size()).isEqualTo(2);
        call(bob, "DELETE", url, null, 204);

        var remaining = get(bob, ALERTS).at("/items/0/messages");
        assertThat(remaining.size()).isOne();
        assertThat(remaining.at("/0/messageId").asLong()).isEqualTo(first);
        assertThat(push.payload(new DirectPushEvent(bob.id(), chat, second))).isEmpty();
    }

    @Test
    void decliningAnUnreadRequestRemovesItsAlertAndSuppressesDelayedPush() throws Exception {
        long chat = open(alice, bob);
        long message = send(alice, chat, "Request");
        assertThat(get(bob, ALERTS).at("/items/0/messages/0/messageId").asLong()).isEqualTo(message);

        call(bob, "DELETE", CHATS + "/" + chat + "/request", null, 204);

        assertThat(get(bob, ALERTS).get("items").size()).isZero();
        assertThat(push.payload(new DirectPushEvent(bob.id(), chat, message))).isEmpty();
    }

    @Test
    void aRebuiltDirectAlertDropsOldTextAfterChangesOrABlock() throws Exception {
        long chat = active();
        long first = send(alice, chat, "Original");
        long second = send(alice, chat, "Removed");
        String url = CHATS + "/" + chat + "/messages/";

        patch(alice, url + first, Map.of("text", "Changed"));
        call(alice, "DELETE", url + second + "/everyone", null, 204);
        assertThat(get(bob, ALERTS).toString()).contains("Changed").doesNotContain("Original", "Removed");

        call(bob, "PUT", BLOCKS + alice.id(), null, 204);
        assertThat(get(bob, ALERTS).get("items").size()).isZero();
    }

    @Test
    void anotherDeviceReadingThroughAMessageClearsOnlyThatPartOfTheAlert() throws Exception {
        long chat = active();
        long first = send(alice, chat, "Read");
        long second = send(alice, chat, "Unread");
        patch(bob, SETTINGS, Map.of("readReceipts", false));

        put(bob, CHATS + "/" + chat + "/read", Map.of("messageId", first));

        var remaining = get(bob, ALERTS).at("/items/0/messages");
        assertThat(remaining.size()).isOne();
        assertThat(remaining.at("/0/messageId").asLong()).isEqualTo(second);
        put(bob, CHATS + "/" + chat + "/read", Map.of("messageId", second));
        assertThat(get(bob, ALERTS).get("items").size()).isZero();
    }

    @Test
    void strangersCannotObserveRequestReadsDeliveryTypingOrDeclines() throws Exception {
        long chat = open(alice, bob);
        String thread = CHATS + "/" + chat;
        assertThat(get(bob, CHATS + "?filter=requests").get("items").size()).isZero();
        long first = send(alice, chat, "Bonjour");
        assertThat(get(bob, CHATS + "?filter=requests").at("/items/0/unreadCount").asLong()).isEqualTo(1);
        assertThat(get(bob, CHATS).get("items").size()).isZero();
        assertThat(get(bob, UNREAD).get("requestUnreadCount").asLong()).isEqualTo(1);
        put(bob, thread + "/read", Map.of("messageId", first));
        put(bob, thread + "/delivered", Map.of("messageId", first));
        assertThat(status(alice, chat, first)).isEqualTo("SENT");
        var error = call(bob, "PUT", thread + "/typing", Map.of("typing", true), 409);
        assertThat(error.at("/code").asString()).isEqualTo("REQUEST_NOT_ACCEPTED");
        assertThat(error.at("/args")).isEqualTo(JSON.createObjectNode());
        call(alice, "POST", thread + "/messages", text("Encore"), 409);
        call(bob, "DELETE", thread + "/request", null, 204);
        assertThat(get(bob, CHATS + "?filter=requests").get("items").size()).isZero();
        assertThat(get(alice, thread).get("status").asString()).isEqualTo("OUTGOING_REQUEST");
        call(alice, "POST", thread + "/messages", text("Encore"), 409);
    }

    @Test
    void requestsHideTheTextUntilAcceptance() throws Exception {
        long chat = open(alice, bob);
        long message = send(alice, chat, "Hello there");

        var payload = push.payload(new DirectPushEvent(bob.id(), chat, message)).orElseThrow();

        assertThat(payload).containsEntry("previewKind", "REQUEST").doesNotContainValue("Hello there");
        put(bob, CHATS + "/" + chat + "/accept", null);

        assertThat(get(alice, "/api/social/notifications/alerts?after=0").at("/0/kind").asString()).isEqualTo("DM_ACCEPTED");
        assertThat(push.payload(new DirectPushEvent(bob.id(), chat, message)).orElseThrow())
                .containsEntry("preview", "Hello there").containsEntry("previewKind", "TEXT");
    }

    @Test
    void theMemberWhoDeclinedARequestOpensItAgainAndAnAcceptanceLetsBothWrite() throws Exception {
        long chat = open(alice, bob);
        String thread = CHATS + "/" + chat;
        send(alice, chat, "Bonjour");
        call(bob, "DELETE", thread + "/request", null, 204);
        call(bob, "PUT", FOLLOWS + alice.id(), null, 200);
        call(alice, "PUT", FOLLOWS + bob.id(), null, 200);

        assertThat(get(bob, "/api/messaging/candidates").at("/items/0/conversationId").isNull()).isTrue();
        assertThat(open(bob, alice)).isEqualTo(chat);
        assertThat(get(bob, thread).get("status").asString()).isEqualTo("INCOMING_REQUEST");
        call(alice, "POST", thread + "/messages", text("Encore"), 409);
        put(bob, thread + "/accept", null);
        send(alice, chat, "Merci");
        send(bob, chat, "Avec plaisir");
        assertThat(get(alice, thread).get("status").asString()).isEqualTo("ACTIVE");
    }

    @Test
    void acceptanceKeepsPrivateReadsAndReceiptsRespectTheCurrentSetting() throws Exception {
        long chat = open(alice, bob);
        String thread = CHATS + "/" + chat;
        long first = send(alice, chat, "Un");
        put(bob, thread + "/read", Map.of("messageId", first));
        put(bob, thread + "/accept", null);
        assertThat(get(bob, CHATS).at("/items/0/status").asString()).isEqualTo("ACTIVE");
        assertThat(status(alice, chat, first)).isEqualTo("SENT");
        long second = send(alice, chat, "Deux");
        put(bob, thread + "/delivered", Map.of("messageId", second));
        assertThat(status(alice, chat, second)).isEqualTo("DELIVERED");
        patch(bob, SETTINGS, Map.of("readReceipts", false));
        put(bob, thread + "/read", Map.of("messageId", second));
        assertThat(get(bob, UNREAD).get("unreadCount").asLong()).isZero();
        patch(bob, SETTINGS, Map.of("readReceipts", true));
        assertThat(status(alice, chat, second)).isEqualTo("DELIVERED");
        long third = send(alice, chat, "Trois");
        put(bob, thread + "/read", Map.of("messageId", third));
        put(bob, thread + "/read", Map.of("messageId", first));
        assertThat(status(alice, chat, third)).isEqualTo("SEEN");
        assertThat(get(bob, UNREAD).get("unreadCount").asLong()).isZero();
    }

    @Test
    void privateProfilesDefaultToFollowersWhileTheExplicitSettingUsesTheOppositeEdge() throws Exception {
        patch(bob, PRIVACY, Map.of("privateProfile", true));
        assertThat(get(bob, SETTINGS).get("effectiveAudience").asString()).isEqualTo("FOLLOWERS");
        assertThat(get(alice, SETTINGS).get("defaultAudience").asString()).isEqualTo("EVERYONE");
        call(alice, "POST", CHATS, Map.of("memberId", bob.id()), 403);
        call(alice, "PUT", FOLLOWS + bob.id(), null, 200);
        call(alice, "POST", CHATS, Map.of("memberId", bob.id()), 403);
        put(bob, "/api/me/follow-requests/" + alice.id() + "/accept", null);
        long chat = open(alice, bob);
        patch(bob, SETTINGS, Map.of("whoCanWrite", "FOLLOWING"));
        call(alice, "POST", CHATS + "/" + chat + "/messages", text("No"), 403);
        call(bob, "PUT", FOLLOWS + alice.id(), null, 200);
        send(alice, chat, "Yes");
        assertThat(get(bob, CHATS).at("/items/0/status").asString()).isEqualTo("ACTIVE");
        patch(bob, SETTINGS, Map.of("whoCanWrite", "NOBODY"));
        call(alice, "POST", CHATS + "/" + chat + "/messages", text("No"), 403);
        assertThat(get(bob, SETTINGS).get("defaultAudience").asString()).isEqualTo("FOLLOWERS");
        patch(bob, SETTINGS, Map.of("useProfileDefault", true));
        assertThat(get(bob, SETTINGS).get("effectiveAudience").asString()).isEqualTo("FOLLOWERS");
    }

    @Test
    void aBlockHidesTheConversationFromTheMemberWhoPlacedItAndClosesItToTheOther() throws Exception {
        long chat = open(alice, bob);
        long message = send(alice, chat, "Privé");
        String thread = CHATS + "/" + chat;
        var event = new DirectPushEvent(bob.id(), chat, message);

        for (Member blocker : List.of(alice, bob)) {
            Member blocked = blocker.equals(alice) ? bob : alice;
            assertThat(get(bob, ALERTS).at("/items/0/messages/0/messageId").asLong()).isEqualTo(message);
            put(blocker, BLOCKS + blocked.id(), null);

            call(blocker, "GET", thread + "/messages", null, 404);
            call(blocker, "GET", thread, null, 404);
            call(blocker, "POST", thread + "/messages", text("No"), 404);
            assertThat(get(blocker, CHATS + "?filter=requests").get("items").size()).isZero();
            assertThat(get(blocker, CHATS).get("items").size()).isZero();
            assertThat(get(blocker, UNREAD).get("unreadCount").asLong()).isZero();

            assertThat(get(blocked, thread).get("closed").asBoolean()).isTrue();
            assertThat(get(blocked, thread + "/messages").at("/items/0/id").asLong()).isEqualTo(message);
            call(blocked, "POST", thread + "/messages", text("No"), 403);
            call(blocked, "POST", CHATS, Map.of("memberId", blocker.id()), 404);

            assertThat(get(alice, ALERTS).get("items").size()).isZero();
            assertThat(get(bob, ALERTS).get("items").size()).isZero();
            assertThat(push.payload(event)).isEmpty();

            call(blocker, "DELETE", BLOCKS + blocked.id(), null, 204);
            assertThat(get(blocker, thread).get("closed").asBoolean()).isFalse();
            assertThat(get(blocked, thread).get("closed").asBoolean()).isFalse();
        }
    }

    @Test
    void aBlockedMemberListsReadsReportsAndHidesWhatTheyReceived() throws Exception {
        long chat = active();
        String thread = CHATS + "/" + chat;
        String messages = thread + "/messages";
        long insult = send(alice, chat, "Insult");
        jdbc.sql("UPDATE users SET avatar_url = '/uploads/avatars/alice.png' WHERE id = ?").param(alice.id()).update();
        assertThat(get(bob, thread).at("/member/avatarUrl").asString()).endsWith("alice.png");

        put(alice, BLOCKS + bob.id(), null);

        var listed = get(bob, CHATS).at("/items/0");
        assertThat(listed.get("closed").asBoolean()).isTrue();
        assertThat(listed.get("unreadCount").asLong()).isOne();
        assertThat(listed.at("/lastMessage/text").asString()).isEqualTo("Insult");
        assertThat(listed.at("/member/pseudo").asString()).isEqualTo(alice.name());
        assertThat(listed.at("/member/deleted").asBoolean()).isFalse();
        assertThat(listed.at("/member/avatarUrl").isNull()).isTrue();
        assertThat(get(bob, UNREAD).get("unreadConversationCount").asLong()).isOne();

        call(bob, "POST", messages + "/" + insult + "/reports", Map.of("reasonCode", "HARASSMENT"), 204);
        call(bob, "POST", thread + "/reports", Map.of("reasonCode", "HARASSMENT"), 204);
        assertThat(jdbc.sql("SELECT evidence::text FROM social_report WHERE conversation_id = ? AND kind = 'MESSAGE'")
                .param(chat).query(String.class).single()).contains("Insult");
        assertThat(jdbc.sql("SELECT count(*) FROM social_report WHERE conversation_id = ? AND kind = 'CONVERSATION'")
                .param(chat).query(Long.class).single()).isOne();

        call(bob, "DELETE", thread, null, 204);
        assertThat(get(bob, CHATS).get("items").size()).isZero();
    }

    @Test
    void theReportOfAMessageKeepsItsReasonApartFromTheWordsOfTheReader() throws Exception {
        long chat = active();
        String thread = CHATS + "/" + chat;
        String typed = thread + "/messages/" + send(alice, chat, "One") + "/reports";
        String fromAnEarlierApp = thread + "/messages/" + send(alice, chat, "Two") + "/reports";
        String inWords = thread + "/messages/" + send(alice, chat, "Three") + "/reports";

        call(bob, "POST", typed, Map.of("reasonCode", "HARASSMENT"), 204);
        call(bob, "POST", fromAnEarlierApp, Map.of("reason", "HARASSMENT"), 204);
        call(bob, "POST", inWords, Map.of("reason", " They insult me "), 204);
        call(bob, "POST", thread + "/reports", Map.of("reasonCode", "SPOILER"), 400);
        call(bob, "POST", thread + "/reports", Map.of("reason", "  "), 400);

        assertThat(jdbc.sql("SELECT concat(reason_code, ' / ', reason) FROM social_report WHERE conversation_id = ? ORDER BY id")
                .param(chat).query(String.class).list()).containsExactly("HARASSMENT / ", "HARASSMENT / ", " / They insult me");
    }

    @Test
    void aBlockedMemberCannotWriteAndLeavesNoReceiptUntilTheBlockIsLifted() throws Exception {
        long chat = active();
        String thread = CHATS + "/" + chat;
        String messages = thread + "/messages";
        long received = send(alice, chat, "Received");
        long own = send(bob, chat, "Own");
        String reaction = messages + "/" + received + "/reaction";
        put(alice, BLOCKS + bob.id(), null);

        var refusal = call(bob, "POST", messages, text("No"), 403);
        assertThat(refusal.get("code").asString()).isEqualTo("RECIPIENT_REFUSES_MESSAGES");
        call(bob, "PATCH", messages + "/" + own, Map.of("text", "Edited"), 403);
        call(bob, "DELETE", messages + "/" + own + "/everyone", null, 403);
        call(bob, "PUT", reaction, Map.of("emoji", "👍"), 403);
        call(bob, "DELETE", reaction, null, 403);
        call(bob, "PUT", thread + "/typing", Map.of("typing", true), 403);
        put(bob, thread + "/delivered", Map.of("messageId", received));
        put(bob, thread + "/read", Map.of("messageId", received));
        assertThat(get(bob, thread).get("unreadCount").asLong()).isZero();

        call(alice, "DELETE", BLOCKS + bob.id(), null, 204);

        assertThat(status(alice, chat, received)).isEqualTo("SENT");
        send(bob, chat, "Open again");
    }

    @Test
    void aRequestFromAMemberWhoThenBlocksCanBeReportedAndDeclined() throws Exception {
        long chat = open(alice, bob);
        String thread = CHATS + "/" + chat;
        long message = send(alice, chat, "Hello");

        put(alice, BLOCKS + bob.id(), null);

        var request = get(bob, CHATS + "?filter=requests").at("/items/0");
        assertThat(request.get("status").asString()).isEqualTo("INCOMING_REQUEST");
        assertThat(request.get("closed").asBoolean()).isTrue();
        call(bob, "PUT", thread + "/accept", null, 403);
        call(bob, "POST", thread + "/messages/" + message + "/reports", Map.of("reasonCode", "SPAM"), 204);
        call(bob, "DELETE", thread + "/request", null, 204);
        assertThat(get(bob, UNREAD).get("requestCount").asLong()).isZero();
        call(bob, "GET", thread, null, 404);

        call(alice, "DELETE", BLOCKS + bob.id(), null, 204);

        assertThat(get(alice, thread).get("status").asString()).isEqualTo("OUTGOING_REQUEST");
    }

    @Test
    void aBlockedMemberKeepsTheHistoryOnceTheMemberWhoBlockedThemLeaves() throws Exception {
        long chat = active();
        String thread = CHATS + "/" + chat;
        send(alice, chat, "Before");
        put(alice, BLOCKS + bob.id(), null);

        call(alice, "DELETE", "/api/users/me", null, 204);

        assertThat(get(bob, thread).at("/member/deleted").asBoolean()).isTrue();
        assertThat(get(bob, thread).get("closed").asBoolean()).isTrue();
        assertThat(get(bob, thread + "/messages").at("/items/0/text").asString()).isEqualTo("Before");
    }

    @Test
    void onlyABlockPlacedByTheViewerFreesThePinOfItsConversation() throws Exception {
        var neighbors = List.of(member("First"), member("Second"), member("Third"), member("Fourth"));
        var threads = new ArrayList<String>();

        for (Member neighbor : neighbors) {
            long chat = open(alice, neighbor);
            send(alice, chat, "Test");
            threads.add(CHATS + "/" + chat);
        }

        for (String thread : threads.subList(0, 3)) {
            patch(alice, thread, Map.of("pinned", true));
        }

        put(neighbors.getFirst(), BLOCKS + alice.id(), null);
        call(alice, "PATCH", threads.getLast(), Map.of("pinned", true), 409);

        put(alice, BLOCKS + neighbors.get(1).id(), null);
        patch(alice, threads.getLast(), Map.of("pinned", true));

        assertThat(get(alice, threads.getFirst()).get("pinned").asBoolean()).isTrue();
    }

    @Test
    void concurrentRetriesProduceOneMessageOneRequestAndOneUnread() throws Exception {
        long chat = open(alice, bob);
        var body = text("Unique");
        var url = CHATS + "/" + chat + "/messages";

        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Long> send = () -> call(alice, "POST", url, body, 201).get("id").asLong();
            var results = pool.invokeAll(List.of(send, send));

            assertThat(results.getFirst().get()).isEqualTo(results.getLast().get());
        }

        assertThat(get(bob, UNREAD).get("unreadCount").asLong()).isEqualTo(1);
        assertThat(get(bob, url).get("items").size()).isEqualTo(1);
        call(alice, "POST", url, Map.of("clientId", body.get("clientId"), "kind", "TEXT", "text", "Changed"), 409);
    }

    @Test
    void messageCursorsWorkInBothDirectionsAndExcludeOnlyTheViewersHiddenRows() throws Exception {
        long chat = active();
        var url = CHATS + "/" + chat + "/messages";
        long first = send(alice, chat, "Un");
        long middle = send(bob, chat, "Deux");
        long last = send(alice, chat, "Trois");
        var recent = get(bob, url + "?limit=2");
        assertThat(recent.at("/items/0/id").asLong()).isEqualTo(middle);
        assertThat(recent.at("/items/1/id").asLong()).isEqualTo(last);
        assertThat(get(bob, url + "?before=" + recent.get("beforeCursor").asLong()).at("/items/0/id").asLong()).isEqualTo(first);
        assertThat(get(bob, url + "?after=" + first + "&limit=1").at("/items/0/id").asLong()).isEqualTo(middle);
        call(bob, "DELETE", url + "/" + middle, null, 204);
        assertThat(get(bob, url).get("items").size()).isEqualTo(2);
        assertThat(get(alice, url).get("items").size()).isEqualTo(3);
        call(bob, "GET", url + "?before=12&after=1", null, 400);
    }

    @Test
    void aWithdrawnReactionCanRingAgainWithoutReplayingDuplicateWrites() throws Exception {
        long chat = active();
        long message = send(alice, chat, "Hello");
        String path = CHATS + "/" + chat + "/messages/" + message + "/reaction";
        String inbox = "/api/social/notifications";
        var reaction = Map.of("emoji", "👍");
        put(bob, path, reaction);
        var notice = get(alice, inbox).at("/items/0");
        long seq = notice.get("seq").asLong();
        put(alice, inbox + "/" + notice.get("id").asString() + "/read", null);

        put(bob, path, reaction);

        assertThat(get(alice, inbox + "/alerts?after=" + seq).size()).isZero();

        call(bob, "DELETE", path, null, 204);
        call(bob, "DELETE", path, null, 204);

        assertThat(get(alice, inbox + "/active?keys=" + notice.get("id").asString()).size()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE message_id = ?")
                .param(message).query(Long.class).single()).isZero();

        put(bob, path, reaction);
        put(bob, path, reaction);
        var fresh = get(alice, inbox + "/alerts?after=" + seq);

        assertThat(fresh.size()).isOne();
        assertThat(fresh.at("/0/kind").asString()).isEqualTo("DM_REACTION");
        assertThat(fresh.at("/0/id").asString()).isNotEqualTo(notice.get("id").asString());

        put(alice, inbox + "/" + fresh.at("/0/id").asString() + "/read", null);
        put(bob, path, Map.of("emoji", "💙"));

        assertThat(get(alice, inbox + "/alerts?after=" + fresh.at("/0/seq").asLong()).size()).isOne();
    }

    @Test
    void repliesReactionsAndRetractionsUpdateLivePreviewsAndUnreadCounts() throws Exception {
        long chat = active();
        var url = CHATS + "/" + chat + "/messages";
        long id = send(alice, chat, "Initial");
        var reply = call(bob, "POST", url, Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "Réponse", "replyToId", id), 201);
        String target = url + "/" + id;
        patch(alice, target, Map.of("text", "Corrigé"));
        assertThat(get(bob, target).get("editedAt").isString()).isTrue();
        assertThat(get(bob, url + "/" + reply.get("id").asLong()).at("/reply/excerpt").asString()).isEqualTo("Corrigé");
        put(bob, target + "/reaction", Map.of("emoji", "👍"));
        put(bob, target + "/reaction", Map.of("emoji", "💙"));
        assertThat(get(alice, "/api/social/notifications").at("/items/0/kind").asString()).isEqualTo("DM_REACTION");
        assertThat(get(alice, target).get("reactions").size()).isEqualTo(1);
        assertThat(get(alice, target).at("/reactions/0/emoji").asString()).isEqualTo("💙");
        call(bob, "DELETE", target + "/everyone", null, 404);
        jdbc.sql("UPDATE dm_message SET created_at = now() - interval '1 month' WHERE id = ?").param(id).update();
        patch(alice, target, Map.of("text", "Revised"));
        assertThat(get(bob, url + "/" + reply.get("id").asLong()).at("/reply/excerpt").asString()).isEqualTo("Revised");
        assertThat(get(alice, target).get("reactions").size()).isOne();
        call(alice, "DELETE", target + "/everyone", null, 204);
        var tombstone = get(bob, target);
        assertThat(tombstone.get("removed").asBoolean()).isTrue();
        assertThat(tombstone.get("text").isNull()).isTrue();
        assertThat(tombstone.get("reactions").size()).isZero();
        assertThat(get(bob, url + "/" + reply.get("id").asLong()).at("/reply/removed").asBoolean()).isTrue();
        assertThat(get(bob, UNREAD).get("unreadCount").asLong()).isZero();
        call(alice, "PATCH", target, Map.of("text", "Retour"), 409);
    }

    @Test
    void aFormerMemberLeavesTheHistoryAndCannotReceiveNewMessages() throws Exception {
        long chat = active();
        String thread = CHATS + "/" + chat;
        String messages = thread + "/messages";
        long first = send(alice, chat, "First message");
        long hidden = send(alice, chat, "Hidden message");
        call(bob, "DELETE", messages + "/" + hidden, null, 204);
        var reply = Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "@" + alice.name(),
                "mentionedUserIds", List.of(alice.id()), "replyToId", first);
        long id = call(bob, "POST", messages, reply, 201).get("id").asLong();
        assertThat(get(bob, messages + "/" + id).get("mentions").size()).isOne();
        assertThat(push.payload(new DirectPushEvent(alice.id(), chat, id))).isPresent();
        call(bob, "POST", messages + "/" + first + "/reports", Map.of("reason", "Spam"), 204);
        patch(bob, thread, Map.of("muted", true, "archived", true));

        call(alice, "DELETE", "/api/users/me", null, 204);

        var history = get(bob, messages).get("items");
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.at("/0/text").asString()).isEqualTo("First message");
        assertThat(history.at("/1/reply/excerpt").asString()).isEqualTo("First message");
        assertThat(history.at("/1/text").asString()).isEqualTo("@" + alice.name());
        assertThat(history.at("/1/mentions").size()).isZero();
        assertThat(get(bob, thread).at("/member/deleted").asBoolean()).isTrue();
        assertThat(get(bob, thread).get("closed").asBoolean()).isTrue();
        assertThat(get(bob, CHATS + "?filter=archived").at("/items/0/member/pseudo").asString()).isEqualTo("Deleted account");
        assertThat(get(bob, thread).get("muted").asBoolean()).isTrue();
        assertThat(jdbc.sql("SELECT count(*) FROM social_report WHERE conversation_id = ?").param(chat).query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT evidence::text FROM social_report WHERE conversation_id = ? AND kind = 'MESSAGE'")
                .param(chat).query(String.class).single()).contains("First message").doesNotContain("Hidden message", alice.name());
        assertThat(push.payload(new DirectPushEvent(alice.id(), chat, id))).isEmpty();
        assertThat(call(bob, "POST", messages, reply, 201).get("id").asLong()).isEqualTo(id);
        call(bob, "POST", messages, text("New message"), 403);
        call(bob, "POST", CHATS, Map.of("memberId", alice.id()), 404);
        call(bob, "GET", "/api/messaging/candidates/" + alice.id(), null, 404);
        call(bob, "PUT", thread + "/typing", Map.of("typing", true), 403);
        call(bob, "PUT", messages + "/" + first + "/reaction", Map.of("emoji", "👍"), 403);
        call(bob, "PATCH", messages + "/" + id, Map.of("text", "Edited"), 403);
        put(bob, thread + "/read", Map.of("messageId", first));
        call(bob, "DELETE", thread, null, 204);
        assertThat(get(bob, messages).get("items").size()).isZero();
    }

    @Test
    void aFormerMemberRequestCanStillBeReportedAndDeclined() throws Exception {
        long chat = open(alice, bob);
        String thread = CHATS + "/" + chat;
        long first = send(alice, chat, "Hello");
        assertThat(push.payload(new DirectPushEvent(bob.id(), chat, first))).isPresent();

        call(alice, "DELETE", "/api/users/me", null, 204);

        assertThat(get(bob, CHATS + "?filter=requests").at("/items/0/member/deleted").asBoolean()).isTrue();
        assertThat(push.payload(new DirectPushEvent(bob.id(), chat, first))).isEmpty();
        call(bob, "PUT", thread + "/accept", null, 403);
        call(bob, "POST", thread + "/reports", Map.of("reason", "Spam"), 204);
        assertThat(jdbc.sql("SELECT evidence = jsonb_build_object('conversation_id', conversation_id) FROM social_report WHERE conversation_id = ?")
                .param(chat).query(Boolean.class).single()).isTrue();
        call(bob, "DELETE", thread + "/request", null, 204);
        assertThat(get(bob, UNREAD).get("requestCount").asLong()).isZero();
        call(bob, "GET", thread, null, 404);
    }

    @Test
    void firstMessageQuotaSurvivesDeclinesAndDoesNotChargeAcceptedThreads() throws Exception {
        long ongoing = active();

        for (int i = 0; i < 10; i++) {
            Member peer = member("Peer");
            long chat = open(alice, peer);
            send(alice, chat, "Bonjour");
            call(peer, "DELETE", CHATS + "/" + chat + "/request", null, 204);
        }

        long next = open(alice, member("Next"));
        call(alice, "POST", CHATS + "/" + next + "/messages", text("Encore"), 429);
        send(alice, ongoing, "Toujours disponible");
    }

    @Test
    void inboxPagingPinLimitSearchAndArchiveArePersonal() throws Exception {
        var ids = new ArrayList<Long>();

        for (int i = 0; i < 4; i++) {
            Member reader = member("Neighbor" + i);
            long id = open(alice, reader);
            send(alice, id, "Test");
            ids.add(id);
        }

        for (long id : ids.subList(0, 3)) {
            patch(alice, CHATS + "/" + id, Map.of("pinned", true));
        }

        call(alice, "PATCH", CHATS + "/" + ids.getLast(), Map.of("pinned", true), 409);
        var page = get(alice, CHATS + "?limit=2");
        var next = get(alice, CHATS + "?limit=2&cursor=" + page.get("nextCursor").asString());
        assertThat(page.at("/items/0/id").asLong()).isEqualTo(ids.get(2));
        assertThat(next.at("/items/1/id").asLong()).isEqualTo(ids.getLast());
        assertThat(get(alice, CHATS + "?q=Neighbor3").get("items").size()).isEqualTo(1);
        patch(alice, CHATS + "/" + ids.getLast(), Map.of("archived", true));
        assertThat(get(alice, CHATS + "?filter=archived").at("/items/0/id").asLong()).isEqualTo(ids.getLast());
        patch(alice, CHATS + "/" + ids.getLast(), Map.of("archived", false));
        assertThat(get(alice, CHATS + "?filter=inbox&q=Neighbor3").at("/items/0/id").asLong()).isEqualTo(ids.getLast());
    }

    @Test
    void pushUsesTheRecipientPreviewSettingMuteAndReadState() throws Exception {
        long chat = active();
        long msg = send(alice, chat, "Bonjour !");
        var event = new DirectPushEvent(bob.id(), chat, msg);
        assertThat(push.payload(event).orElseThrow()).containsEntry("preview", "Bonjour !").containsEntry("groupKey", "dm:" + chat)
                .containsEntry("channel", "direct_messages").doesNotContainKey("notificationId");
        patch(bob, SETTINGS, Map.of("pushPreviews", false));
        assertThat(push.payload(event).orElseThrow()).containsEntry("preview", "Nouveau message").containsEntry("previewKind", "HIDDEN");
        patch(bob, CHATS + "/" + chat, Map.of("muted", true));
        assertThat(push.payload(event)).isEmpty();
        patch(bob, CHATS + "/" + chat, Map.of("muted", false));
        assertThat(push.payload(event)).isPresent();
        put(bob, CHATS + "/" + chat + "/read", Map.of("messageId", msg));
        assertThat(push.payload(event)).isEmpty();
    }

    @Test
    void messagesEnforceMembershipContentAndVisibilityOfMentions() throws Exception {
        long chat = active();
        String url = CHATS + "/" + chat + "/messages";
        Member outsider = member("Outsider");
        call(outsider, "GET", url, null, 404);
        call(outsider, "POST", url, text("Autre"), 404);
        call(alice, "POST", url, text("a".repeat(2001)), 400);
        call(alice, "POST", url, text("\u00a0 \u202f"), 400);
        call(alice, "POST", url, Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", "https://example.test/g.gif"), 400);
        var gif = call(alice, "POST", url, Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", "https://media.klipy.com/g.gif"), 201);
        assertThat(gif.get("gifUrl").asString()).endsWith("/g.gif");
        var mentions = call(alice, "POST", url, Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "@" + bob.name(),
                "mentionedUserIds", List.of(bob.id())), 201);
        assertThat(mentions.at("/mentions/0/id").asLong()).isEqualTo(bob.id());
        put(outsider, BLOCKS + alice.id(), null);
        var unlinked = call(alice, "POST", url, Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", "@" + outsider.name(),
                "mentionedUserIds", List.of(outsider.id())), 201);
        assertThat(unlinked.get("mentions").size()).isZero();
        call(bob, "POST", url + "/" + gif.get("id").asLong() + "/reports", Map.of("reason", "Contenu abusif"), 204);
        call(outsider, "POST", url + "/" + gif.get("id").asLong() + "/reports", Map.of("reason", "Autre"), 404);
    }

    @Test
    void aGifKeepsWhatThePickerKnewOfItSoThatThePeerCanSaveIt() throws Exception {
        long chat = active();
        String url = CHATS + "/" + chat + "/messages";
        call(alice, "POST", url, Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", "https://media.klipy.com/g.gif",
                "gifPreviewUrl", "https://media.klipy.com/g.jpg", "gifId", "happy-cat", "gifWidth", 220, "gifHeight", 160), 201);
        call(alice, "POST", url, Map.of("clientId", UUID.randomUUID(), "kind", "GIF", "gifUrl", "https://media.klipy.com/old.gif"), 201);

        var page = call(bob, "GET", url, null, 200);

        assertThat(page.at("/items/0/gifPreviewUrl").asString()).endsWith("/g.jpg");
        assertThat(page.at("/items/0/gifId").asString()).isEqualTo("happy-cat");
        assertThat(page.at("/items/0/gifWidth").asInt()).isEqualTo(220);
        assertThat(page.at("/items/1/gifId").asString()).startsWith("url-");
        assertThat(page.at("/items/1/gifPreviewUrl").asString()).endsWith("/old.gif");
    }

    @Test
    void shareCardsUseAnOwnedQuoteAndTheSpoilerGateOfTheRecipient() throws Exception {
        long novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Book', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();

        try {
            long chapter = jdbc.sql("""
                    INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                    SELECT novel_id, id, 1, 'Chapter', now(), '/c/1'
                    FROM novel_editions WHERE novel_id = ? RETURNING id
                    """).param(novel).query(Long.class).single();
            long opening = jdbc.sql("""
                    INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                    SELECT novel_id, id, 0, 'Prologue', now(), '/c/0'
                    FROM novel_editions WHERE novel_id = ? RETURNING id
                    """).param(novel).query(Long.class).single();
            new MemberRows(jdbc).read(bob.id(), opening);
            long quote = call(alice, "POST", "/api/chapters/" + chapter + "/quotes",
                    Map.of("blockIndex", 0, "startOffset", 0, "endOffset", 6, "text", "Secret",
                            "textHash", BlockHashes.of("Secret line")), 201).get("id").asLong();
            long chat = active();
            String messages = CHATS + "/" + chat + "/messages";
            var book = call(alice, "POST", messages, share("NOVEL", novel), 201);
            assertThat(book.at("/share/novelTitle").asString()).isEqualTo("Book");
            var chapterCard = call(alice, "POST", messages, share("CHAPTER", chapter), 201);
            assertThat(chapterCard.at("/share/chapterId").asLong()).isEqualTo(chapter);
            long card = call(alice, "POST", messages, share("QUOTE", quote), 201).get("id").asLong();
            String target = messages + "/" + card;
            var hidden = get(bob, target);
            assertThat(hidden.at("/share/spoilerHidden").asBoolean()).isTrue();
            assertThat(hidden.at("/share/quoteText").isNull()).isTrue();
            assertThat(hidden.at("/share/spoiler").asBoolean()).isFalse();
            call(bob, "GET", target + "/anchor", null, 403);
            assertThat(get(bob, target + "?reveal=true").at("/share/quoteText").asString()).isEqualTo("Secret");
            assertThat(get(bob, target + "/anchor?reveal=true").get("blockIndex").asInt()).isZero();
            call(bob, "POST", messages, share("QUOTE", quote), 404);
            new MemberRows(jdbc).read(bob.id(), chapter);
            assertThat(get(bob, target).at("/share/quoteText").asString()).isEqualTo("Secret");
            assertThat(get(bob, target + "/anchor").get("chapterId").asLong()).isEqualTo(chapter);
            call(alice, "PUT", "/api/quotes/" + quote + "/spoiler", null, 204);
            assertThat(get(bob, target).at("/share/spoiler").asBoolean()).isTrue();
            assertThat(get(bob, target).at("/share/spoilerHidden").asBoolean()).isFalse();
            call(alice, "DELETE", target + "/everyone", null, 204);
            call(bob, "GET", target + "/anchor?reveal=true", null, 404);
            long kept = call(alice, "POST", messages, share("QUOTE", quote), 201).get("id").asLong();

            call(alice, "DELETE", "/api/users/me", null, 204);

            assertThat(get(bob, messages + "/" + kept).at("/share/spoiler").asBoolean()).isTrue();
            assertThat(get(bob, messages + "/" + kept).at("/share/quoteText").asString()).isEqualTo("Secret");
            assertThat(get(bob, messages + "/" + kept + "/anchor").get("chapterId").asLong()).isEqualTo(chapter);
        } finally {
            Works.remove(jdbc, List.of(novel));
        }
    }

    @Test
    void typingOnlyReachesAMemberWhoStillTakesMessagesFromTheWriter() throws Exception {
        long chat = active();
        send(alice, chat, "Before");
        String typing = CHATS + "/" + chat + "/typing";

        patch(bob, SETTINGS, Map.of("whoCanWrite", "NOBODY"));
        var denied = call(alice, "PUT", typing, Map.of("typing", true), 403);
        assertThat(denied.get("code").asString()).isEqualTo("RECIPIENT_REFUSES_MESSAGES");

        patch(bob, SETTINGS, Map.of("whoCanWrite", "FOLLOWING"));
        put(alice, typing, Map.of("typing", true));
    }

    @Test
    void theOtherMemberCanUpdateAnOpenChatWhenTheAudienceChanges() throws Exception {
        long chat = active();
        send(alice, chat, "Before");

        try (var body = stream(alice)) {
            var reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));

            patch(bob, SETTINGS, Map.of("whoCanWrite", "NOBODY"));
            var closed = nextEvent(reader);
            assertThat(closed.get("kind").asString()).isEqualTo("CONVERSATION");
            assertThat(closed.get("conversationId").asLong()).isEqualTo(chat);

            patch(bob, SETTINGS, Map.of("useProfileDefault", true));
            assertThat(nextEvent(reader).get("conversationId").asLong()).isEqualTo(chat);

            patch(bob, PRIVACY, Map.of("privateProfile", true));
            assertThat(nextEvent(reader).get("conversationId").asLong()).isEqualTo(chat);
        }
    }

    @Test
    void blockingAndUnblockingRefreshTheOpenChatWithoutNamingTheBlocker() throws Exception {
        long chat = active();
        send(alice, chat, "Before");

        try (var body = stream(bob); var secondPhone = stream(alice)) {
            var reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
            var otherDevice = new BufferedReader(new InputStreamReader(secondPhone, StandardCharsets.UTF_8));

            put(alice, BLOCKS + bob.id(), null);

            var blocked = nextEvent(reader);
            assertThat(blocked.get("kind").asString()).isEqualTo("REFRESH");
            assertThat(blocked.get("conversationId").isNull()).isTrue();
            assertThat(nextEvent(otherDevice).get("kind").asString()).isEqualTo("REFRESH");

            call(alice, "DELETE", BLOCKS + bob.id(), null, 204);
            assertThat(nextEvent(reader).get("kind").asString()).isEqualTo("REFRESH");
            assertThat(nextEvent(otherDevice).get("kind").asString()).isEqualTo("REFRESH");
        }
    }

    private InputStream stream(Member member) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + "/api/messaging/stream");
        var request = HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + member.token()).GET().build();
        var connection = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        assertThat(connection.statusCode()).isEqualTo(200);

        return connection.body();
    }

    @Test
    void authenticatedStreamsBroadcastCommittedMessagesAndTypingWithoutStoringTyping() throws Exception {
        long chat = active();

        try (var body = stream(bob)) {
            var reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
            long message = send(alice, chat, "Premier");
            var received = nextEvent(reader);
            assertThat(received.get("messageId").asLong()).isEqualTo(message);
            assertThat(received.get("kind").asString()).isEqualTo("MESSAGE");
            put(alice, CHATS + "/" + chat + "/typing", Map.of("typing", true));
            var typing = nextEvent(reader);
            assertThat(typing.get("kind").asString()).isEqualTo("TYPING");
            assertThat(typing.get("expiresAt").isString()).isTrue();
            assertThat(get(bob, CHATS + "/" + chat + "/messages").get("items").size()).isEqualTo(1);
        }
    }

    private static JsonNode nextEvent(BufferedReader reader) throws Exception {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> reader.lines().filter(line -> line.startsWith("data:"))
                .map(line -> JSON.readTree(line.substring(5))).filter(event -> event.has("kind"))
                .findFirst().orElseThrow()).get(8, java.util.concurrent.TimeUnit.SECONDS);
    }

    private static Map<String, Object> share(String kind, long object) {
        return Map.of("kind", kind, "objectId", object, "clientId", UUID.randomUUID());
    }

    private long unreadConversation(Member sender, long start) {
        long chat = jdbc.sql("""
                INSERT INTO dm_conversation(direct_low, direct_high, first_sender, started_at)
                VALUES (?, ?, ?, to_timestamp(?)) RETURNING id
                """).params(bob.id(), sender.id(), sender.id(), start).query(Long.class).single();
        jdbc.sql("INSERT INTO dm_member(conversation_id, user_id) VALUES (?, ?), (?, ?)")
                .params(chat, sender.id(), chat, bob.id()).update();
        jdbc.sql("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, body, created_at)
                SELECT ?, ?, gen_random_uuid(), repeat('a', 64), 'TEXT', 'Message ' || n, to_timestamp(? + n)
                FROM generate_series(1, 6) n ORDER BY n
                """).params(chat, sender.id(), start).update();

        return chat;
    }

    private long active() throws Exception {
        call(bob, "PUT", FOLLOWS + alice.id(), null, 200);

        return open(alice, bob);
    }

    private long open(Member sender, Member recipient) throws Exception {
        return call(sender, "POST", CHATS, Map.of("memberId", recipient.id()), 200).get("id").asLong();
    }

    private long send(Member sender, long chat, String text) throws Exception {
        return call(sender, "POST", CHATS + "/" + chat + "/messages", text(text), 201).get("id").asLong();
    }

    private String status(Member member, long chat, long id) throws Exception {
        return get(member, CHATS + "/" + chat + "/messages/" + id).get("status").asString();
    }

    private static Map<String, Object> text(String text) {
        return Map.of("clientId", UUID.randomUUID(), "kind", "TEXT", "text", text);
    }

    private JsonNode get(Member member, String uri) throws Exception {
        return call(member, "GET", uri, null, 200);
    }

    private void put(Member member, String uri, @Nullable Object data) throws Exception {
        call(member, "PUT", uri, data, 204);
    }

    private void patch(Member member, String uri, Object data) throws Exception {
        call(member, "PATCH", uri, data, 200);
    }

    private JsonNode call(Member member, String method, String path, @Nullable Object data, int expected)
            throws Exception {
        var body = data == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(data));
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + member.token()).header("Content-Type", "application/json").method(method, body).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(expected);

        return response.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(response.body());
    }

    private Member member(String name) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String pseudo = name + suffix;
        String email = pseudo + "@example.test";
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single();
        users.add(id);
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(id).update();
        var claims = JwtClaimsSet.builder().subject(email).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
        String token = tokens.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        return new Member(id, pseudo, token);
    }

    private record Member(long id, String name, String token) {}
}
