package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.GZIPOutputStream;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.catalog.extension.ExtensionSiteResponse;

/**
 * Two devices of one member syncing through the real server, as the app does: a compressed batch with its token, the
 * answer that echoes it, the page the other device pulls, and an equal stamp the greater device id wins on both.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfiguration.class)
class SyncControllerTwoDevicesTest {

    private static final String SOURCE = "romans";
    private static final String PHONE = "00000000-0000-4000-8000-00000000000a";
    private static final String TABLET = "00000000-0000-4000-8000-00000000000b";
    private static final JsonMapper JSON = JsonMapper.shared();

    private final HttpClient http = HttpClient.newHttpClient();
    @LocalServerPort private int port;
    @Autowired private JdbcClient jdbc;
    @Autowired private JwtEncoder tokens;
    @MockitoBean private ExtensionIndexService extensions;

    private long account;
    private String token = "";
    private String url = "";

    @BeforeEach
    void signIn() {
        String pseudo = "reader" + UUID.randomUUID().toString().substring(0, 8);
        String email = pseudo + "@example.test";
        account = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) "
                + "RETURNING id").params(pseudo, email).query(Long.class).single();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(email).issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600)).build();
        token = tokens.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        url = "/roman/" + pseudo;
        when(extensions.requireSite(anyString()))
                .thenReturn(new ExtensionSiteResponse(SOURCE, SOURCE, "fr", Set.of("romans.example")));
    }

    @AfterEach
    void signOut() {
        jdbc.sql("DELETE FROM users WHERE id = ?").param(account).update();
    }

    @Test
    void whatThePhoneReadsReachesTheTabletAndTheTabletsNotesReachThePhone() throws Exception {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);
        long now = System.currentTimeMillis();

        JsonNode echo = phone.send(List.of(novel(Map.of("favorite", Map.of("addedAt", now, "at", now)),
                chapter(1, Map.of("read", Map.of("value", true, "at", now)), 90_000))));
        JsonNode pulled = only(tablet.send(List.of()));

        assertThat(echo.at("/novels/0/favorite/at").asLong()).isEqualTo(now);
        assertThat(pulled.at("/favorite/addedAt").asLong()).isEqualTo(now);
        assertThat(pulled.at("/chapters/0/read/value").asBoolean()).isTrue();
        assertThat(pulled.at("/chapters/0/durationTotal").asLong()).isEqualTo(90_000);

        tablet.send(List.of(novel(Map.of("notes", Map.of("value", "Relire", "at", now + 1)))));

        assertThat(only(phone.send(List.of())).at("/notes/value").asString()).isEqualTo("Relire");
    }

    @Test
    void anEqualStampGoesToTheGreaterDeviceOnBothDevices() throws Exception {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);
        long at = System.currentTimeMillis();

        phone.send(List.of(novel(Map.of("notes", Map.of("value", "phone", "at", at)))));
        JsonNode tablets = tablet.send(List.of(novel(Map.of("notes", Map.of("value", "tablet", "at", at)))));
        JsonNode phones = phone.send(List.of(novel(Map.of("notes", Map.of("value", "phone", "at", at)))));

        assertThat(List.of(only(tablets).at("/notes/value").asString(), only(phones).at("/notes/value").asString()))
                .containsExactly("tablet", "tablet");
    }

    @Test
    void aBatchSentAgainAfterALostAnswerCountsTheReadingTimeOnce() throws Exception {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);
        List<Map<String, Object>> reading = List.of(novel(Map.of(), chapter(1, Map.of(), 60_000)));
        UUID batch = UUID.randomUUID();

        phone.send(reading, batch);
        phone.lastBatch = null;
        phone.send(reading, batch);

        assertThat(only(tablet.send(List.of())).at("/chapters/0/durationTotal").asLong()).isEqualTo(60_000);
    }

    @Test
    void aNegativeReadingTimeAddsNothingAndTheRestOfTheBatchApplies() throws Exception {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);

        phone.send(List.of(novel(Map.of(), chapter(1, Map.of(), 60_000), chapter(2, Map.of(), -593_463))));
        phone.send(List.of(novel(Map.of(), chapter(1, Map.of(), -593_463), chapter(3, Map.of(), 5_000))));

        JsonNode chapters = only(tablet.send(List.of())).get("chapters");

        assertThat(chapters.valueStream().collect(Collectors.toMap(chapter -> chapter.get("url").asString(),
                chapter -> chapter.get("durationTotal").asLong())))
                .containsEntry(url + "/1", 60_000L).containsEntry(url + "/3", 5_000L)
                .doesNotContainValue(-593_463L);
    }

    @SafeVarargs
    private Map<String, Object> novel(Map<String, Object> groups, Map<String, Object>... chapters) {
        Map<String, Object> novel = new HashMap<>(groups);
        novel.putAll(Map.of("source", SOURCE, "url", url, "snapshot", Map.of("title", "Saga"),
                "categories", List.of(), "chapters", List.of(chapters)));

        return novel;
    }

    private Map<String, Object> chapter(int number, Map<String, Object> groups, long durationAdd) {
        Map<String, Object> chapter = new HashMap<>(groups);
        chapter.putAll(Map.of("url", url + "/" + number, "name", "Chapter " + number, "number", number,
                "durationAdd", durationAdd));

        return chapter;
    }

    private static JsonNode only(JsonNode answer) {
        assertThat(answer.get("novels").size()).as("novels of %s", answer).isEqualTo(1);

        return answer.at("/novels/0");
    }

    private static byte[] gzip(String body) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        try (GZIPOutputStream zip = new GZIPOutputStream(bytes)) {
            zip.write(body.getBytes(StandardCharsets.UTF_8));
        }

        return bytes.toByteArray();
    }

    /** A device of the member, keeping its last acknowledged batch and its cursor as the app does. */
    private final class Device {

        private final String id;
        @Nullable private UUID lastBatch;
        @Nullable private String cursor;

        private Device(String id) {
            this.id = id;
        }

        JsonNode send(List<Map<String, Object>> novels) throws Exception {
            return send(novels, UUID.randomUUID());
        }

        JsonNode send(List<Map<String, Object>> novels, UUID batch) throws Exception {
            Map<String, Object> request = new HashMap<>(Map.of("accountId", account, "deviceId", id,
                    "batchId", batch.toString(), "clock", System.currentTimeMillis(), "novels", novels,
                    "categories", List.of(), "historyClears", List.of(), "preferences", List.of()));
            request.put("lastBatchId", lastBatch == null ? null : lastBatch.toString());
            request.put("cursor", cursor);
            HttpRequest post = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/sync"))
                    .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json").header("Content-Encoding", "gzip")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(gzip(JSON.writeValueAsString(request)))).build();
            HttpResponse<String> response = http.send(post, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            JsonNode answer = JSON.readTree(response.body());
            lastBatch = UUID.fromString(answer.get("appliedBatch").asString());
            cursor = answer.get("cursor").asString();

            return answer;
        }
    }
}
