package com.novelrealm.module.messaging.stream;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient;
import com.novelrealm.module.messaging.conversation.ConversationInboxServiceIntegrationTest.MessagingApiClient.Member;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
class MessagingStreamServiceIntegrationTest {

    private static final String STREAM = "/api/messaging/stream";
    private static final long WAIT_SECONDS = 8;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<BufferedReader> readers = new ArrayList<>();

    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;

    private MessagingApiClient api;
    private Member alice;
    private Member bob;

    @BeforeEach
    void prepare() {
        api = new MessagingApiClient(jdbc, tokens, port);
        alice = api.member("Alice");
        bob = api.member("Bob");
    }

    @AfterEach
    void clean() throws Exception {
        for (BufferedReader reader : readers) {
            reader.close();
        }

        api.clean();
    }

    @Test
    void eachMessagingStreamCountsOnlyTheNoticesItsDeviceUnderstands() throws Exception {
        var classic = open(request(bob, "phone").header("User-Agent", "okhttp/5.0.0").build());
        var current = open(request(bob, "tablet").header("User-Agent", "okhttp/5.0.0").header("X-Inbox", "2").build());
        jdbc.sql("""
                WITH post AS (INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Hi') RETURNING id, author_id)
                INSERT INTO social_notice(user_id, actor_id, post_id, kind)
                SELECT ?, author_id, id, 'POST_MENTION' FROM post
                """).params(alice.id(), bob.id()).update();

        api.follow(alice, bob);

        assertThat(nextData(classic)).hasValueSatisfying(data -> assertThat(data).contains("\"unreadCount\":1"));
        assertThat(nextData(current)).hasValueSatisfying(data -> assertThat(data).contains("\"unreadCount\":2"));
    }

    @Test
    void aDeviceThatReconnectsEndsItsOwnPreviousStreamAndNoOther() throws Exception {
        api.follow(bob, alice);
        long chat = api.open(alice, bob);
        BufferedReader phone = stream(bob, "phone");
        BufferedReader tablet = stream(bob, "tablet");

        BufferedReader phoneAgain = stream(bob, "phone");
        long message = api.send(alice, chat, "Bonjour");

        assertThat(nextData(phone)).isEmpty();
        assertThat(nextData(tablet)).hasValueSatisfying(data -> assertThat(data).contains("\"messageId\":" + message));
        assertThat(nextData(phoneAgain)).hasValueSatisfying(data -> assertThat(data).contains("\"messageId\":" + message));
    }

    @Test
    void manyReconnectionsOfOneDeviceNeverEvictAnotherDevice() throws Exception {
        api.follow(bob, alice);
        long chat = api.open(alice, bob);
        BufferedReader tablet = stream(bob, "tablet");

        for (int reconnection = 0; reconnection <= 10; reconnection++) {
            stream(bob, "phone");
        }

        long message = api.send(alice, chat, "Toujours là");

        assertThat(nextData(tablet)).hasValueSatisfying(data -> assertThat(data).contains("\"messageId\":" + message));
    }

    @Test
    void whatABlockedMemberDoesReachesTheirOwnDevicesAlone() throws Exception {
        api.follow(bob, alice);
        long chat = api.open(alice, bob);
        String thread = MessagingApiClient.CHATS + "/" + chat;
        String block = "/api/me/blocks/" + bob.id();
        long received = api.send(alice, chat, "Received");
        api.call(alice, "PUT", block, null, 204);
        BufferedReader blocker = stream(alice, "phone");
        BufferedReader blocked = stream(bob, "phone");

        api.call(bob, "PUT", thread + "/read", Map.of("messageId", received), 204);
        api.call(bob, "DELETE", thread + "/messages/" + received, null, 204);
        api.call(alice, "DELETE", block, null, 204);
        long message = api.send(bob, chat, "Open again");

        assertThat(nextData(blocked)).hasValueSatisfying(data -> assertThat(data).contains("RECEIPT", "\"messageId\":" + received));
        assertThat(List.of(nextData(blocker).orElseThrow(), nextData(blocker).orElseThrow()))
                .as("only the bell and an anonymous refresh follow the lifted block")
                .satisfiesExactlyInAnyOrder(
                        data -> assertThat(data).contains("unreadCount"),
                        data -> assertThat(data).contains("\"kind\":\"REFRESH\"", "\"conversationId\":null", "\"messageId\":null"));
        assertThat(nextData(blocker)).hasValueSatisfying(data -> assertThat(data).contains("\"messageId\":" + message));
    }

    @Test
    void aDeviceIdOutsideLettersDigitsAndDashesIsRefused() throws Exception {
        var response = http.send(request(bob, "phone%20one").build(), HttpResponse.BodyHandlers.discarding());

        assertThat(response.statusCode()).isEqualTo(400);
    }

    private BufferedReader stream(Member member, String device) throws Exception {
        return open(request(member, device).build());
    }

    private BufferedReader open(HttpRequest request) throws Exception {
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        assertThat(response.statusCode()).isEqualTo(200);
        var reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8));
        readers.add(reader);

        // The ping of the opening: once it is read, the server holds the stream in its topic.
        assertThat(reader.readLine()).isEqualTo(":ping");

        return reader;
    }

    private HttpRequest.Builder request(Member member, String device) {
        var uri = URI.create("http://127.0.0.1:" + port + STREAM + "?device=" + device);

        return HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + member.token()).GET();
    }

    /** The data of the next event, or nothing once the server ended the stream. */
    private static Optional<String> nextData(BufferedReader reader) throws Exception {
        return CompletableFuture.supplyAsync(() -> reader.lines().filter(line -> line.startsWith("data:")).findFirst())
                .get(WAIT_SECONDS, TimeUnit.SECONDS);
    }
}
