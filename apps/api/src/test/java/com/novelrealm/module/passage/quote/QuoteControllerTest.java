package com.novelrealm.module.passage.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;

import com.novelrealm.module.catalog.chapter.ChapterNotFoundException;
import com.novelrealm.module.passage.anchor.QuoteAnchorResponse;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

class QuoteControllerTest extends QuoteControllerFixtureTest {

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
        when(anchors.resolveAnchor(EMAIL, 9L)).thenReturn(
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
        when(anchors.resolveAnchor(EMAIL, 9L)).thenThrow(new ApiException(PassageErrorKind.QUOTE_NOT_FOUND));

        assertThat(mvc.get().uri("/api/quotes/9/anchor"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("{\"status\": 404, \"code\": \"QUOTE_NOT_FOUND\", \"args\": {}}");
    }

    @Test
    @WithMockUser(EMAIL)
    void deletesAQuote() {
        assertThat(mvc.delete().uri("/api/quotes/9"))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(changes).delete(EMAIL, 9L);
    }

    @Test
    @WithMockUser(EMAIL)
    void marksAQuoteAsASpoilerAndTakesTheMarkBack() {
        assertThat(mvc.put().uri("/api/quotes/9/spoiler")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.delete().uri("/api/quotes/9/spoiler")).hasStatus(HttpStatus.NO_CONTENT);

        verify(changes).markSpoiler(EMAIL, 9L, true);
        verify(changes).markSpoiler(EMAIL, 9L, false);
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundWhenMarkingTheQuoteOfAnotherReader() {
        doThrow(new ApiException(PassageErrorKind.QUOTE_NOT_FOUND)).when(changes).markSpoiler(EMAIL, 9L, true);

        assertThat(mvc.put().uri("/api/quotes/9/spoiler")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void refusesAnAnonymousReader() {
        assertThat(mvc.get().uri("/api/me/quotes")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/api/chapters/4/quotes")).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
