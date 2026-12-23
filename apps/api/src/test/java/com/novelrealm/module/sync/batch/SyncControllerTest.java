package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.sync.exchange.SyncRequest;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.failure.SyncErrorKind;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(controllers = SyncController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.REGEX, pattern = "com\\.novelrealm\\.(module\\.account|platform\\.security)\\..*"))
@WithMockUser(SyncControllerTest.EMAIL)
class SyncControllerTest {

    static final String EMAIL = "reader@example.com";

    private static final UUID BATCH = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final String NOVEL = """
            {"source": "romans", "url": "/roman/saga", "snapshot": {"title": "Saga"}, "categories": [],
             "favorite": {"addedAt": 1, "at": 2},
             "chapters": [{"url": "/roman/saga/1", "name": "One", "number": 1, "durationAdd": 0,
                           "read": {"value": true, "at": 3}}]}
            """;
    private static final Map<String, String> BATCH_FIELDS = Map.of(
            "accountId", "7",
            "deviceId", "\"00000000-0000-4000-8000-000000000001\"",
            "batchId", "\"" + BATCH + "\"",
            "clock", "5",
            "novels", "[" + NOVEL + "]",
            "categories", """
                    [{"uuid": "00000000-0000-4000-8000-000000000003", "name": {"value": "Read", "at": 4}}]
                    """,
            "historyClears", "[{\"scope\": \"*\", \"at\": 6}]",
            "preferences", "[{\"key\": \"reader.theme\", \"value\": \"\\\"dark\\\"\", \"at\": 7}]");

    private static final SyncResponse EMPTY_PAGE = new SyncResponse(BATCH, 1_000L, "0", false, false, List.of(),
            List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private SyncService syncService;

    @Test
    void answersTheEchoAndThePageOfTheBatch() {
        when(syncService.sync(eq(EMAIL), any())).thenReturn(EMPTY_PAGE);

        assertThat(post(batch(Map.of())))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("""
                        {"appliedBatch": "00000000-0000-4000-8000-000000000002", "serverTime": 1000, "cursor": "0",
                         "more": false, "reset": false, "novels": [], "categories": [], "historyClears": [],
                         "preferences": [], "clamped": [], "merges": [], "categoryMerges": [], "rejected": []}
                        """);
    }

    @Test
    void answersConflictForABatchBuiltForAnotherAccount() {
        when(syncService.sync(eq(EMAIL), any())).thenThrow(new ApiException(SyncErrorKind.SYNC_ACCOUNT_MISMATCH));

        assertThat(post(batch(Map.of())))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.code").isEqualTo("SYNC_ACCOUNT_MISMATCH");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            accountId     | 0                           | accountId              | INVALID_ID
            deviceId      | null                        | deviceId               | FIELD_REQUIRED
            batchId       | null                        | batchId                | FIELD_REQUIRED
            novels        | null                        | novels                 | FIELD_REQUIRED
            historyClears | [{"scope": " ", "at": 1}]   | historyClears[0].scope | FIELD_REQUIRED
            preferences   | [{"key": "theme", "at": 1}] | preferences[0].value   | FIELD_REQUIRED
            """)
    void refusesABatchOutOfShape(String field, String value, String path, String code) {
        assertThat(post(batch(Map.of(field, value))))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[?(@.field == '" + path + "')].code").asArray()
                .contains(code);
        verify(syncService, never()).sync(any(), any());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            source   | ""              | novels[0].source         | FIELD_REQUIRED
            snapshot | null            | novels[0].snapshot       | FIELD_REQUIRED
            snapshot | {"title": null} | novels[0].snapshot.title | FIELD_REQUIRED
            """)
    void refusesANovelOutOfShape(String field, String value, String path, String code) {
        assertThat(post(batch(Map.of("novels", "[" + novel(Map.of(field, value), "") + "]"))))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[?(@.field == '" + path + "')].code").asArray()
                .contains(code);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            url  | ""   | novels[0].chapters[0].url  | FIELD_REQUIRED
            name | null | novels[0].chapters[0].name | FIELD_REQUIRED
            """)
    void refusesAChapterOutOfShape(String field, String value, String path, String code) {
        Map<String, String> chapter = new TreeMap<>(Map.of("url", "\"/roman/saga/1\"", "name", "\"\"", "number", "1",
                "durationAdd", "0"));
        chapter.put(field, value);

        assertThat(post(batch(Map.of("novels", "[" + novel(Map.of(), json(chapter)) + "]"))))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[?(@.field == '" + path + "')].code").asArray()
                .contains(code);
    }

    @Test
    void refusesMoreNovelsThanOneBatchMaySend() {
        String novels = "[" + String.join(",", Collections.nCopies(SyncRequest.MAX_NOVELS + 1, NOVEL)) + "]";

        assertThat(post(batch(Map.of("novels", novels))))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("SIZE_OUT_OF_RANGE");
    }

    @Test
    void readsABatchSentCompressed() throws IOException {
        when(syncService.sync(eq(EMAIL), any())).thenReturn(EMPTY_PAGE);

        assertThat(mvc.post().uri("/api/sync").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.CONTENT_ENCODING, "gzip").content(gzip(batch(Map.of()))))
                .hasStatusOk()
                .bodyJson().extractingPath("$.appliedBatch").isEqualTo(BATCH.toString());
        verify(syncService).sync(eq(EMAIL), argThat(request -> request.novels().size() == 1));
    }

    @Test
    void refusesABodyThatSaysGzipButIsNot() {
        assertThat(post(batch(Map.of())).header(HttpHeaders.CONTENT_ENCODING, "gzip"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verify(syncService, never()).sync(any(), any());
    }

    @Test
    void refusesABatchThatInflatesPastTheLimit() throws IOException {
        String padded = batch(Map.of("cursor", "\"" + " ".repeat(SyncBodyFilter.MAX_BODY_BYTES) + "\""));

        assertThat(mvc.post().uri("/api/sync").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.CONTENT_ENCODING, "gzip").content(gzip(padded)))
                .hasStatus(HttpStatus.CONTENT_TOO_LARGE);

        verify(syncService, never()).sync(any(), any());
    }

    @Test
    void refusesAnUncompressedBatchPastTheLimit() {
        String padded = batch(Map.of("cursor", "\"" + " ".repeat(SyncBodyFilter.MAX_BODY_BYTES) + "\""));

        assertThat(post(padded)).hasStatus(HttpStatus.CONTENT_TOO_LARGE);

        verify(syncService, never()).sync(any(), any());
    }

    @Test
    void aCharacterNoTextMayHoldInAChapterNameBecomesAReplacementRatherThanRefusingTheBatch() {
        when(syncService.sync(eq(EMAIL), any())).thenReturn(EMPTY_PAGE);
        String chapter = "{\"url\": \"/roman/saga/1\", \"name\": \"Chapter \\ud83d \\u0000\", \"number\": 1, "
                + "\"durationAdd\": 0}";

        assertThat(post(batch(Map.of("novels", "[" + novel(Map.of(), chapter) + "]")))).hasStatusOk();

        verify(syncService).sync(eq(EMAIL), argThat(request -> request.novels().getFirst().chapters().getFirst()
                .name().equals("Chapter \uFFFD \uFFFD")));
    }

    private static byte[] gzip(String body) throws IOException {
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();

        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            gzip.write(body.getBytes(StandardCharsets.UTF_8));
        }

        return compressed.toByteArray();
    }

    private static String batch(Map<String, String> changed) {
        Map<String, String> fields = new TreeMap<>(BATCH_FIELDS);
        fields.putAll(changed);

        return json(fields);
    }

    private static String novel(Map<String, String> changed, String chapters) {
        Map<String, String> fields = new TreeMap<>(Map.of("source", "\"romans\"", "url", "\"/roman/saga\"",
                "snapshot", "{\"title\": \"Saga\"}", "categories", "[]", "chapters", "[" + chapters + "]"));
        fields.putAll(changed);

        return json(fields);
    }

    private static String json(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(field -> "\"" + field.getKey() + "\": " + field.getValue().strip())
                .collect(Collectors.joining(", ", "{", "}"));
    }

    private MockMvcTester.MockMvcRequestBuilder post(String body) {
        return mvc.post().uri("/api/sync").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
