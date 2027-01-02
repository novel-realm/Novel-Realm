package com.novelrealm.module.catalog.sheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.catalog.extension.UnknownSourceException;
import com.novelrealm.module.catalog.sheet.SheetLookupRequest.SheetAddressRequest;
import com.novelrealm.module.catalog.sheet.SheetReportResponse.ReportedChapterResponse;

@WebMvcTest(controllers = SheetController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.REGEX, pattern = "com\\.novelrealm\\.(module\\.account|platform\\.security)\\..*"))
@WithMockUser(SheetControllerTest.EMAIL)
class SheetControllerTest {

    static final String EMAIL = "reader@example.com";

    private static final Map<String, String> REPORT_FIELDS = Map.of(
            "source", "\"romans\"",
            "address", "\"/roman/saga\"",
            "language", "\"fr\"",
            "title", "\"Saga\"",
            "chapters", """
                    [{"address": "/roman/saga/1", "name": "One", "number": 1.5, "publishedAt": "2026-12-01T08:00:00Z"}]
                    """);
    private static final String REPORT = report(Map.of());
    private static final SheetReportResponse ADDED = new SheetReportResponse(7L, 12L, true, 1,
            List.of(new ReportedChapterResponse(40L, "/roman/saga/1", 1, new BigDecimal("1.50"))));

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private SheetService sheetService;

    @Test
    void answersCreatedWithTheIdsOfTheChaptersForTheFirstReportOfAPage() {
        when(sheetService.report(eq(EMAIL), any())).thenReturn(ADDED);

        assertThat(post("/api/sheets", REPORT))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"novelId": 7, "editionId": 12, "created": true, "added": 1,
                         "chapters": [{"id": 40, "address": "/roman/saga/1", "chapterNumber": 1, "sourceNumber": 1.50}]}
                        """);
    }

    @Test
    void answersOkForAPageKnownAlready() {
        when(sheetService.report(eq(EMAIL), any()))
                .thenReturn(new SheetReportResponse(7L, 12L, false, 0, ADDED.chapters()));

        assertThat(post("/api/sheets", REPORT)).hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$.created").isEqualTo(false);
    }

    @Test
    void answersTheCodeOfASourceTheIndexDoesNotList() {
        when(sheetService.report(eq(EMAIL), any())).thenThrow(new UnknownSourceException());

        assertThat(post("/api/sheets", REPORT))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .bodyJson().extractingPath("$.code").isEqualTo("SOURCE_UNKNOWN");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            source     | "Romans"                           | source              | INVALID_FORMAT
            source     | ""                                 | source              | FIELD_REQUIRED
            source     | "lnreader:royal road"              | source              | INVALID_FORMAT
            source     | "lnreader:royal:road"              | source              | INVALID_FORMAT
            source     | "LNReader:royalroad"               | source              | INVALID_FORMAT
            address    | " "                                | address             | FIELD_REQUIRED
            language   | "french"                           | language            | INVALID_FORMAT
            title      | " "                                | title               | FIELD_REQUIRED
            coverUrl   | "http://img.example/a.jpg"         | coverUrl            | INVALID_FORMAT
            joinWorkId | 0                                  | joinWorkId          | INVALID_ID
            chapters   | null                               | chapters            | FIELD_REQUIRED
            chapters   | [{"address": null}]                | chapters[0].address | FIELD_REQUIRED
            chapters   | [{"address": "a", "number": -1}]   | chapters[0].number  | VALUE_TOO_SMALL
            """)
    void refusesAReportOutOfShape(String field, String value, String path, String code) {
        String report = report(Map.of(field, value));

        assertThat(post("/api/sheets", report))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[?(@.field == '" + path + "')].code").asArray()
                .contains(code);
        verify(sheetService, never()).report(any(), any());
    }

    @Test
    void takesTheNameOfASourceOfARepositoryUpToTwoHundredCharacters() {
        when(sheetService.report(eq(EMAIL), any())).thenReturn(ADDED);
        String longest = "lnreader:" + "a".repeat(191);

        assertThat(post("/api/sheets", report(Map.of("source", "\"" + longest + "\"", "address", "\"123\""))))
                .hasStatus(HttpStatus.CREATED);
        assertThat(post("/api/sheets", report(Map.of("source", "\"" + longest + "a\""))))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("SIZE_OUT_OF_RANGE");
    }

    @Test
    void refusesMoreThanTwoThousandChaptersInOneReport() {
        String chapter = "{\"address\": \"/c\"}";
        String report = report(Map.of("chapters", "[" + String.join(",", Collections.nCopies(2_001, chapter)) + "]"));

        assertThat(post("/api/sheets", report))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("SIZE_OUT_OF_RANGE");
    }

    @Test
    void tellsWhichPagesAreKnown() {
        when(sheetService.lookup(new SheetLookupRequest(List.of(new SheetAddressRequest("romans", "/roman/saga")))))
                .thenReturn(List.of(new SheetLookupResponse("romans", "/roman/saga", 7L, 12L, 4.5, 2, 1)));

        assertThat(post("/api/sheets/lookup", """
                {"entries": [{"source": "romans", "address": "/roman/saga"}]}
                """))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("""
                        [{"source": "romans", "address": "/roman/saga", "novelId": 7, "editionId": 12,
                          "averageRating": 4.5, "ratingCount": 2, "readerCount": 1}]
                        """);
    }

    @Test
    void refusesALookupOfMoreThanFiftyPages() {
        String entry = "{\"source\": \"romans\", \"address\": \"/a\"}";
        String entries = String.join(",", Collections.nCopies(51, entry));

        assertThat(post("/api/sheets/lookup", "{\"entries\": [" + entries + "]}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        verify(sheetService, never()).lookup(any());
    }

    /** The report of the tests, with these fields in raw JSON in place of its own. */
    private static String report(Map<String, String> changed) {
        Map<String, String> fields = new TreeMap<>(REPORT_FIELDS);
        fields.putAll(changed);

        return fields.entrySet().stream()
                .map(field -> "\"" + field.getKey() + "\": " + field.getValue().strip())
                .collect(Collectors.joining(", ", "{", "}"));
    }

    private MockMvcTester.MockMvcRequestBuilder post(String uri, String body) {
        return mvc.post().uri(uri).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
