package com.novelrealm.module.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(controllers = ReviewController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.REGEX, pattern = "com\\.novelrealm\\.(module\\.account|platform\\.security)\\..*"))
class ReviewControllerTest {

    private static final String EMAIL = "reader@example.com";
    private static final String WRITTEN_AT = "2026-01-02T03:04:05Z";
    private static final int MULTIPLE_CHOICES = 300;
    private static final ReviewResponse REVIEW = new ReviewResponse(
            1L, 3L, "reader", null, 4, "Good", Instant.parse(WRITTEN_AT), Instant.parse(WRITTEN_AT), false, null, false);

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ReviewService reviewService;

    @Test
    @WithMockUser(EMAIL)
    void listsTheReviewsOfANovelInAPageEnvelope() {
        when(reviewService.listForNovel(EMAIL, 7L, 0, 10))
                .thenReturn(new PageImpl<>(List.of(REVIEW), PageRequest.of(0, 10), 1));

        assertThat(mvc.get().uri("/api/novels/7/reviews"))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("""
                        {"content": [{"id": 1, "userId": 3, "pseudo": "reader", "avatarUrl": null, "rating": 4,
                                      "body": "Good", "createdAt": "2026-01-02T03:04:05Z",
                                      "updatedAt": "2026-01-02T03:04:05Z", "authorDeleted": false, "spoiler": false, "postId": null}],
                         "page": 0, "size": 10, "totalElements": 1, "totalPages": 1}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void passesThePageAndTheSizeOfTheQuery() {
        when(reviewService.listForNovel(EMAIL, 7L, 2, 5)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(2, 5), 10));

        assertThat(mvc.get().uri("/api/novels/7/reviews").param("page", "2").param("size", "5"))
                .hasStatusOk()
                .bodyJson().extractingPath("$.totalElements").isEqualTo(10);
    }

    @Test
    @WithMockUser(EMAIL)
    void summarizesTheRatingsOfANovel() {
        when(reviewService.summarizeWithDistribution(7L))
                .thenReturn(new ReviewSummaryResponse(4.5, 2, Map.of(5, 1L, 4, 1L), true, "Author"));

        assertThat(mvc.get().uri("/api/novels/7/reviews/summary"))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("""
                        {"average": 4.5, "count": 2, "distribution": {"5": 1, "4": 1}, "reviewTextVisible": true}""");
    }

    @Test
    @WithMockUser(EMAIL)
    void returnsTheReviewOfTheSignedInReader() {
        when(reviewService.getOwn(EMAIL, 7L)).thenReturn(REVIEW);

        assertThat(mvc.get().uri("/api/novels/7/reviews/me"))
                .hasStatusOk()
                .bodyJson().extractingPath("$.body").isEqualTo("Good");
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundWhenTheReaderHasNoReview() {
        when(reviewService.getOwn(EMAIL, 7L)).thenThrow(new ReviewNotFoundException(7L));

        assertThat(mvc.get().uri("/api/novels/7/reviews/me"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("""
                        {"status": 404, "code": "REVIEW_NOT_FOUND"}""");
    }

    @Test
    @WithMockUser(EMAIL)
    void savesTheReviewOfTheSignedInReader() {
        when(reviewService.upsert(EMAIL, 7L, new UpsertReviewRequest(4, "Good"))).thenReturn(REVIEW);

        assertThat(mvc.put().uri("/api/novels/7/reviews").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":4,\"body\":\"Good\"}"))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("{\"id\": 1, \"userId\": 3}");
    }

    @Test
    @WithMockUser(EMAIL)
    void rejectsARatingAboveFiveStars() {
        assertThat(mvc.put().uri("/api/novels/7/reviews").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":6}"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verify(reviewService, never()).upsert(any(), any(), any());
    }

    @Test
    @WithMockUser(EMAIL)
    void rejectsANegativeReviewTargetBeforeSaving() {
        assertThat(mvc.put().uri("/api/novels/7/reviews").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":4,\"expectedReviewId\":-1}"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(reviewService);
    }

    @Test
    @WithMockUser(EMAIL)
    void deletesTheReviewOfTheSignedInReader() {
        assertThat(mvc.delete().uri("/api/novels/7/reviews/me").with(csrf())).hasStatus(HttpStatus.NO_CONTENT);

        verify(reviewService).deleteOwn(EMAIL, 7L, null);
    }

    @Test
    void refusesAnAnonymousReader() {
        assertThat(mvc.get().uri("/api/novels/7/reviews/me")).satisfies(result ->
                assertThat(result.getResponse().getStatus()).isGreaterThanOrEqualTo(MULTIPLE_CHOICES));

        verifyNoInteractions(reviewService);
    }
}
