package com.novelrealm.module.passage.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.catalog.chapter.ChapterNotFoundException;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(QuoteController.class)
@Import(SecurityConfig.class)
class QuoteControllerTest {

    private static final String EMAIL = "reader@example.com";
    private static final QuoteResponse QUOTE = new QuoteResponse(
            9L, "She drew her blade.", 7L, "Blades", null, 4L, 2, "The duel", Instant.parse("2026-12-01T00:00:00Z"), null,
            null, "Iris Vey", true, null, null);
    private static final String QUOTE_JSON = """
            {"id": 9, "quotedText": "She drew her blade.", "novelId": 7, "novelTitle": "Blades",
             "novelCoverUrl": null, "chapterId": 4, "chapterNumber": 2, "chapterTitle": "The duel",
             "createdAt": "2026-12-01T00:00:00Z", "publishedPostId": null, "card": null, "novelAuthor": "Iris Vey",
             "spoiler": true, "novelRef": null, "chapterRef": null}
            """;

    private static final QuoteService.QuoteCreation CREATED = new QuoteService.QuoteCreation(QUOTE, true);

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private QuoteService quoteService;

    @MockitoBean
    private QuoteCollectionService collectionService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @WithMockUser(EMAIL)
    void keepsAQuote() {
        when(quoteService.create(EMAIL, 4L, null, selection(1, 0, 19, null))).thenReturn(CREATED);

        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":0,\"endOffset\":19}"))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isStrictlyEqualTo(QUOTE_JSON);
    }

    @Test
    @WithMockUser(EMAIL)
    void answersOkWithTheFirstQuoteWhenTheSameRangeIsKeptAgain() {
        when(quoteService.create(EMAIL, 4L, null, selection(1, 0, 19, null)))
                .thenReturn(new QuoteService.QuoteCreation(QUOTE, false));

        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":0,\"endOffset\":19}"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo(QUOTE_JSON);
    }

    @Test
    @WithMockUser(EMAIL)
    void passesTheKeyOfASaveThePhoneMaySendAgain() {
        when(quoteService.create(EMAIL, 4L, "a-save", selection(1, 0, 19, null))).thenReturn(CREATED);

        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .header("Idempotency-Key", "a-save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":0,\"endOffset\":19}"))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    @WithMockUser(EMAIL)
    void acceptsAnOptionalEndingBlockWithAnOffsetLocalToIt() {
        when(quoteService.create(EMAIL, 4L, null, selection(1, 9, 2, 3))).thenReturn(CREATED);

        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":9,\"endOffset\":2,\"endBlockIndex\":3}"))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isStrictlyEqualTo(QUOTE_JSON);
    }

    @Test
    @WithMockUser(EMAIL)
    void passesTheTextAndTheHashesOfAnAppThatHashesItsBlocks() {
        String hash = "0123456789abcdef";
        CreateQuoteRequest hashed = new CreateQuoteRequest(1, 0, 2, 2, "Her\n\nblade", hash, null, hash, hash);
        when(quoteService.create(EMAIL, 4L, null, hashed)).thenReturn(CREATED);

        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":0,\"endOffset\":2,\"endBlockIndex\":2,"
                                + "\"text\":\"Her\\n\\nblade\",\"textHash\":\"" + hash + "\","
                                + "\"nextHash\":\"" + hash + "\",\"endTextHash\":\"" + hash + "\","
                                + "\"rangeHash\":\"" + hash + "\"}"))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    @WithMockUser(EMAIL)
    void refusesAHashOfAnotherShapeOrATextTooLong() {
        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":0,\"endOffset\":2,\"rangeHash\":\"ABC\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("ANCHOR_INVALID");
        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":0,\"endOffset\":2,\"text\":\""
                                + "x".repeat(501) + "\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("QUOTE_TOO_LONG");
    }

    @Test
    @WithMockUser(EMAIL)
    void refusesAQuoteWithoutEnd() {
        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":0}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    @WithMockUser(EMAIL)
    void answersBadRequestForAnEmptySelection() {
        when(quoteService.create(EMAIL, 4L, null, selection(1, 3, 4, null)))
                .thenThrow(new ApiException(PassageErrorKind.SELECTION_EMPTY));

        assertThat(mvc.post().uri("/api/chapters/4/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":1,\"startOffset\":3,\"endOffset\":4}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("{\"status\": 400, \"code\": \"SELECTION_EMPTY\", \"args\": {}}");
    }

    @Test
    @WithMockUser(EMAIL)
    void listsTheQuotesOfAChapterWithTheirPlace() {
        String hash = "0123456789abcdef";
        String next = "fedcba9876543210";
        when(collectionService.listInChapter(EMAIL, 4L)).thenReturn(List.of(
                new ChapterQuoteResponse(QUOTE, 1, 9, 2, 3, hash, null, next, hash)));

        assertThat(mvc.get().uri("/api/chapters/4/quotes"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("[{\"quote\": " + QUOTE_JSON + ", \"blockIndex\": 1, \"startOffset\": 9,"
                        + " \"endOffset\": 2, \"endBlockIndex\": 3, \"textHash\": \"0123456789abcdef\","
                        + " \"prevHash\": null, \"nextHash\": \"fedcba9876543210\","
                        + " \"rangeHash\": \"0123456789abcdef\"}]");
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundForTheQuotesOfAnUnknownChapter() {
        when(collectionService.listInChapter(EMAIL, 4L)).thenThrow(new ChapterNotFoundException(4L));

        assertThat(mvc.get().uri("/api/chapters/4/quotes"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("{\"status\": 404, \"code\": \"CHAPTER_NOT_FOUND\", \"args\": {}}");
    }

    @Test
    @WithMockUser(EMAIL)
    void listsTheCollectionWithItsFilters() {
        QuoteListRequest request = new QuoteListRequest(7L, "blade", "oldest", 30, 1, 5, List.of(8L, 9L));
        when(collectionService.list(EMAIL, request))
                .thenReturn(new PageImpl<>(List.of(QUOTE), PageRequest.of(1, 5), 6));

        assertThat(mvc.get().uri("/api/me/quotes")
                        .param("novelId", "7").param("novelIds", "8", "9")
                        .param("q", "blade").param("sort", "oldest")
                        .param("days", "30").param("page", "1").param("size", "5"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("{\"content\": [" + QUOTE_JSON + "],"
                        + " \"page\": 1, \"size\": 5, \"totalElements\": 6, \"totalPages\": 2}");
    }

    @Test
    @WithMockUser(EMAIL)
    void listsTheWholeCollectionWithTheDefaults() {
        when(collectionService.list(EMAIL, new QuoteListRequest(null, null, null, 0, 0, 20, null)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(mvc.get().uri("/api/me/quotes"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("{\"content\": [], \"size\": 20}");
    }

    @Test
    @WithMockUser(EMAIL)
    void countsTheQuotesByNovel() {
        when(collectionService.countsByNovel(EMAIL))
                .thenReturn(List.of(new NovelQuoteCountResponse(7L, "Blades", 3, null)));

        assertThat(mvc.get().uri("/api/me/quotes/counts"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo(
                        "[{\"novelId\": 7, \"novelTitle\": \"Blades\", \"count\": 3, \"novelRef\": null}]");
    }

    @Test
    @WithMockUser(EMAIL)
    void tellsWhereAQuoteStandsToday() {
        when(quoteService.resolveAnchor(EMAIL, 9L)).thenReturn(
                new QuoteAnchorResponse(false, -1, 4L, 7L, "0123456789abcdef", null, "fedcba9876543210", 1, null,
                        null, null));

        assertThat(mvc.get().uri("/api/quotes/9/anchor"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .isStrictlyEqualTo("{\"alive\": false, \"blockIndex\": -1, \"chapterId\": 4, \"novelId\": 7,"
                        + " \"textHash\": \"0123456789abcdef\", \"prevHash\": null,"
                        + " \"nextHash\": \"fedcba9876543210\", \"blockCount\": 1, \"rangeHash\": null,"
                        + " \"novelRef\": null, \"chapterRef\": null}");
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundForTheQuoteOfAnotherReader() {
        when(quoteService.resolveAnchor(EMAIL, 9L)).thenThrow(new ApiException(PassageErrorKind.QUOTE_NOT_FOUND));

        assertThat(mvc.get().uri("/api/quotes/9/anchor"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("{\"status\": 404, \"code\": \"QUOTE_NOT_FOUND\", \"args\": {}}");
    }

    @Test
    @WithMockUser(EMAIL)
    void deletesAQuote() {
        assertThat(mvc.delete().uri("/api/quotes/9"))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(quoteService).delete(EMAIL, 9L);
    }

    @Test
    @WithMockUser(EMAIL)
    void marksAQuoteAsASpoilerAndTakesTheMarkBack() {
        assertThat(mvc.put().uri("/api/quotes/9/spoiler")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.delete().uri("/api/quotes/9/spoiler")).hasStatus(HttpStatus.NO_CONTENT);

        verify(quoteService).markSpoiler(EMAIL, 9L, true);
        verify(quoteService).markSpoiler(EMAIL, 9L, false);
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundWhenMarkingTheQuoteOfAnotherReader() {
        doThrow(new ApiException(PassageErrorKind.QUOTE_NOT_FOUND)).when(quoteService).markSpoiler(EMAIL, 9L, true);

        assertThat(mvc.put().uri("/api/quotes/9/spoiler")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void refusesAnAnonymousReader() {
        assertThat(mvc.get().uri("/api/me/quotes")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/api/chapters/4/quotes")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private static CreateQuoteRequest selection(
            int blockIndex, int startOffset, int endOffset, @Nullable Integer endBlock) {
        return new CreateQuoteRequest(blockIndex, startOffset, endOffset, endBlock, null, null, null, null, null);
    }
}
