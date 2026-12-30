package com.novelrealm.module.passage.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;

import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

class QuoteControllerCreationTest extends QuoteControllerFixtureTest {

    private static final QuoteService.QuoteCreation CREATED = new QuoteService.QuoteCreation(QUOTE, true);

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

    private static CreateQuoteRequest selection(
            int blockIndex, int startOffset, int endOffset, @Nullable Integer endBlock) {
        return new CreateQuoteRequest(blockIndex, startOffset, endOffset, endBlock, null, null, null, null, null);
    }
}
