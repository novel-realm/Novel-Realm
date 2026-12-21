package com.novelrealm.module.notification.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class FcmPushAdapterTest {

    private static final String LOOPBACK = "127.0.0.1";
    private static final String SEND_PATH = "/v1/projects/novel-realm/messages:send";
    private static final PushRequest REPLY = new PushRequest("device-token", Map.of("type", "COMMENT_REPLY"), true, "social");

    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void sendsTheMessageWithTheTokenOfTheServiceAccount() {
        answerWith(200, "{\"name\": \"projects/novel-realm/messages/1\"}");

        assertThat(adapter().send(REPLY)).isEqualTo(PushStatus.SENT);
        assertThat(authorization.get()).isEqualTo("Bearer oauth-token");
        assertThat(body.get())
                .contains("\"token\":\"device-token\"")
                .contains("\"type\":\"COMMENT_REPLY\"")
                .contains("\"priority\":\"HIGH\"")
                .contains("\"collapse_key\":\"social\"");
    }

    @Test
    void directMessagesNeverReplaceOneAnotherOrASilentRefresh() {
        answerWith(200, "{}");

        adapter().send(new PushRequest("device-token", Map.of("payloadType", "DIRECT_MESSAGE"), true, null));

        assertThat(body.get()).contains("\"priority\":\"HIGH\"").doesNotContain("collapse_key");
    }

    @Test
    void aMessageThatMayWaitIsOfNormalPriority() {
        answerWith(200, "{}");

        adapter().send(new PushRequest("device-token", Map.of(), false, "chapters"));

        assertThat(body.get()).contains("\"priority\":\"NORMAL\"");
    }

    @Test
    void anUnregisteredTokenIsGone() {
        answerWith(404, fcmError("NOT_FOUND", "Requested entity was not found.", "UNREGISTERED"));

        assertThat(adapter().send(REPLY)).isEqualTo(PushStatus.TOKEN_GONE);
    }

    @Test
    void aTokenThatIsNotOneIsGone() {
        answerWith(400, fcmError("INVALID_ARGUMENT",
                "The registration token is not a valid FCM registration token", "INVALID_ARGUMENT"));

        assertThat(adapter().send(REPLY)).isEqualTo(PushStatus.TOKEN_GONE);
    }

    @Test
    void aTokenOfAnotherProjectFailsWithoutForgettingTheDevice() {
        answerWith(403, fcmError("PERMISSION_DENIED", "SenderId mismatch", "SENDER_ID_MISMATCH"));

        assertThat(adapter().send(REPLY)).isEqualTo(PushStatus.FAILED);
    }

    @Test
    void aBareNotFoundFailsWithoutForgettingTheDevice() {
        answerWith(404, "<html>Not Found</html>");

        assertThat(adapter().send(REPLY)).isEqualTo(PushStatus.FAILED);
    }

    @Test
    void anErrorCodeOutsideAnFcmErrorIsNotRead() {
        answerWith(404, "{\"error\": {\"details\": [{\"errorCode\": \"UNREGISTERED\"}]}}");

        assertThat(adapter().send(REPLY)).isEqualTo(PushStatus.FAILED);
    }

    @Test
    void aRefusalOfTheMessageKeepsTheToken() {
        answerWith(400, "{\"error\": {\"status\": \"INVALID_ARGUMENT\", \"message\": \"Invalid JSON payload\"}}");

        assertThat(adapter().send(REPLY)).isEqualTo(PushStatus.FAILED);
    }

    @Test
    void anUnavailableFcmFails() {
        answerWith(503, "{}");

        assertThat(adapter().send(REPLY)).isEqualTo(PushStatus.TRANSIENT);
    }

    private static String fcmError(String status, String message, String errorCode) {
        return """
                {"error": {"status": "%s", "message": "%s", "details": [
                  {"@type": "type.googleapis.com/google.firebase.fcm.v1.FcmError", "errorCode": "%s"}]}}
                """.formatted(status, message, errorCode);
    }

    private FcmPushAdapter adapter() {
        Date expiry = Date.from(Instant.now().plusSeconds(3_600));
        GoogleCredentials credentials = GoogleCredentials.create(new AccessToken("oauth-token", expiry));

        return new FcmPushAdapter("http://" + LOOPBACK + ":" + server.getAddress().getPort(), credentials,
                "novel-realm");
    }

    private void answerWith(int status, String answer) {
        server.createContext(SEND_PATH, exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, status, answer);
        });
    }

    private static void respond(HttpExchange exchange, int status, String answer) throws IOException {
        byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);

        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
