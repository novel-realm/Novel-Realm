package com.novelrealm.module.moderation.alert;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class DiscordWebhookServiceTest {

    private static final String SECRET = "/api/webhooks/1/secret-token";
    private static final int NO_CONTENT = 204;
    private static final int TOO_MANY_REQUESTS = 429;

    private HttpServer server;
    private final List<String> bodies = new ArrayList<>();
    private final List<String> lengths = new ArrayList<>();
    private int status = NO_CONTENT;

    @BeforeEach
    void startDiscord() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext(SECRET, this::answer);
        server.start();
    }

    @AfterEach
    void stopDiscord() {
        server.stop(0);
    }

    @Test
    void aMessageIsPostedWholeWithoutAnyMention() {
        assertThat(service().post("A new report is waiting")).isTrue();
        assertThat(bodies).singleElement().asString()
                .contains("\"content\":\"A new report is waiting\"", "\"allowed_mentions\":{\"parse\":[]}");
        assertThat(lengths).containsExactly(String.valueOf(bodies.getFirst().length()));
    }

    @Test
    void aRefusalAndASilenceAreReportedWithoutTheSecretAddress(CapturedOutput output) {
        DiscordWebhookService service = service();

        status = TOO_MANY_REQUESTS;
        assertThat(service.post("Refused")).isFalse();
        server.stop(0);
        assertThat(service.post("Unanswered")).isFalse();

        assertThat(output).contains("429", "ResourceAccessException").doesNotContain("secret-token");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "secret-token", "ftp://localhost/secret-token",
            "https://discord.example/secret-token with a space"})
    void withoutAUsableAddressTheAlertsAreOff(String webhook, CapturedOutput output) {
        DiscordWebhookService service = new DiscordWebhookService(webhook);

        assertThat(service.isEnabled()).isFalse();
        assertThat(service.post("Nobody hears it")).isTrue();
        assertThat(output).doesNotContain("secret-token");
    }

    @Test
    void anAddressNothingCanAnswerFailsAsASilenceDoes(CapturedOutput output) {
        assertThat(new DiscordWebhookService("http://localhost:99999" + SECRET).post("Unsent")).isFalse();
        assertThat(output).doesNotContain("secret-token");
    }

    private DiscordWebhookService service() {
        return new DiscordWebhookService("http://localhost:" + server.getAddress().getPort() + SECRET);
    }

    private void answer(HttpExchange exchange) throws IOException {
        bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        lengths.add(exchange.getRequestHeaders().getFirst("Content-Length"));
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }
}
