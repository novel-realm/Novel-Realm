package com.novelrealm.module.discussion.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.discussion.comment.ChapterCommentPageResponse;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

@WebMvcTest(controllers = ChapterCommentController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.REGEX, pattern = "com\\.novelrealm\\.(module\\.account|platform\\.security)\\..*"))
class ChapterCommentControllerTest {

    private static final String EMAIL = "reader@example.com";
    private static final Instant WRITTEN_AT = Instant.parse("2026-12-01T00:00:00Z");
    private static final ChapterCommentResponse COMMENT = new ChapterCommentResponse(
            10L, 3L, "reader", null, "Hello", false, true, false, WRITTEN_AT, WRITTEN_AT,
            List.of(), null, null, null, null, null, List.of(), List.of(), 2L, 0L, 1, List.of(), false, false, true, null);

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ChapterThreadService threadService;

    @MockitoBean
    private ChapterCommentCountService countService;

    @MockitoBean
    private ChapterCommentService commentService;

    @MockitoBean
    private OwnChapterCommentService ownCommentService;

    @Test
    @WithMockUser(EMAIL)
    void anOversizedCommentReportsTheLimitOnTheBodyField() {
        assertThat(mvc.post().uri("/api/chapters/4/comments").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"" + "a".repeat(2001) + "\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"code":"VALIDATION_FAILED","args":{},
                         "violations":[{"field":"body","code":"MESSAGE_TOO_LONG","args":{"max":"2000"}}]}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void anInvalidMessageIsABadRequest() {
        when(commentService.create(any(), any(), any(), any())).thenThrow(
                new ApiException(DiscussionErrorKind.INVALID_EMOJI));

        assertThat(mvc.post().uri("/api/chapters/4/comments").with(csrf())
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Hello\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"status": 400, "code": "INVALID_EMOJI", "args": {}}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void tooManyMentionsIsABadRequest() {
        when(commentService.create(any(), any(), any(), any())).thenThrow(
                new ApiException(DiscussionErrorKind.TOO_MANY_MENTIONS, Map.of("max", 5)));

        assertThat(mvc.post().uri("/api/chapters/4/comments").with(csrf())
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Hello\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"status": 400, "code": "TOO_MANY_MENTIONS", "args": {"max":"5"}}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void aBurstOfMessagesIsTooManyRequests() {
        when(commentService.create(any(), any(), any(), any())).thenThrow(
                new ApiException(ErrorKind.Platform.TOO_MANY_REQUESTS));

        assertThat(mvc.post().uri("/api/chapters/4/comments").with(csrf())
                        .header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Hello\"}"))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .bodyJson().isLenientlyEqualTo("""
                        {"status": 429, "code": "TOO_MANY_REQUESTS", "message": "Too many requests."}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void listsTheThreadsOfAChapterInAPageEnvelopeWithoutATotalPastTheFirstPage() {
        when(threadService.listThreads(EMAIL, 4L, new ThreadPageRequest("discussed", 1, 10))).thenReturn(
                ChapterCommentPageResponse.from(new PageImpl<>(List.of(COMMENT), PageRequest.of(1, 10), 11), null));

        assertThat(mvc.get().uri("/api/chapters/4/comments").param("sort", "discussed").param("page", "1"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        {"content": [{"id": 10, "userId": 3, "pseudo": "reader", "avatarUrl": null, "body": "Hello",
                                      "deleted": false, "mine": true, "edited": false, "authorDeleted": false, "spoiler": false, "removable": true,
                                      "createdAt": "2026-12-01T00:00:00Z", "updatedAt": "2026-12-01T00:00:00Z",
                                      "mentions": [], "gifUrl": null, "gifPreviewUrl": null, "gifId": null,
                                      "gifWidth": null, "gifHeight": null, "reactions": [],
                                      "myReactions": [], "likes": 2, "dislikes": 0, "myVote": 1, "replies": []}],
                         "page": 1, "size": 10, "totalElements": 11, "totalPages": 2}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void theFirstPageOfThreadsCarriesTheTotalOfTheChapter() {
        when(threadService.listThreads(EMAIL, 4L, new ThreadPageRequest(null, 0, 10))).thenReturn(
                ChapterCommentPageResponse.from(new PageImpl<>(List.of(COMMENT), PageRequest.of(0, 10), 1), 3L));

        assertThat(mvc.get().uri("/api/chapters/4/comments"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("{\"page\": 0, \"totalElements\": 1, \"total\": 3}");
    }

    @Test
    @WithMockUser(EMAIL)
    void countsTheMessagesOfAChapter() {
        when(countService.count(EMAIL, 4L)).thenReturn(5L);

        assertThat(mvc.get().uri("/api/chapters/4/comments/count"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("{\"count\": 5}");
    }

    @Test
    @WithMockUser(EMAIL)
    void countsTheMessagesOfEachChapterOfANovelByChapterId() {
        when(countService.countsByNovel(EMAIL, 7L)).thenReturn(Map.of(2L, 5L));

        assertThat(mvc.get().uri("/api/novels/7/comment-counts"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("{\"2\": 5}");
    }

    @Test
    @WithMockUser(EMAIL)
    void postsAMessageUnderTheChapter() {
        when(commentService.create(EMAIL, 4L, null, new CreateChapterCommentRequest("Hello", null, null, null, null, null, null, null, null)))
                .thenReturn(COMMENT);

        assertThat(mvc.post().uri("/api/chapters/4/comments").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Hello\"}"))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("{\"id\": 10, \"mine\": true}");
    }

    @Test
    @WithMockUser(EMAIL)
    void slowsDownAnAuthorWhoPostsTooFast() {
        var limited = new ApiException(ErrorKind.Platform.TOO_MANY_REQUESTS);
        limited.getHeaders().set(HttpHeaders.RETRY_AFTER, "15");
        when(commentService.create(any(), any(), any(), any())).thenThrow(limited);

        assertThat(mvc.post().uri("/api/chapters/4/comments").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Hello\"}"))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasHeader(HttpHeaders.RETRY_AFTER, "15")
                .bodyJson().isLenientlyEqualTo("{\"code\": \"TOO_MANY_REQUESTS\"}");
    }

    @Test
    @WithMockUser(EMAIL)
    void refusesAnEditWithoutABody() {
        assertThat(mvc.patch().uri("/api/comments/10").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verify(ownCommentService, never()).update(anyString(), any(), any());
    }

    @Test
    @WithMockUser(EMAIL)
    void forbidsEditingTheMessageOfAnotherUser() {
        when(ownCommentService.update(EMAIL, 10L, new UpdateChapterCommentRequest("New", null, null)))
                .thenThrow(new ApiException(DiscussionErrorKind.COMMENT_NOT_OWNED));

        assertThat(mvc.patch().uri("/api/comments/10").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"New\"}"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().isLenientlyEqualTo("""
                        {"status": 403, "code": "COMMENT_NOT_OWNED", "args": {}}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void deletesTheMessageOfTheSignedInUser() {
        assertThat(mvc.delete().uri("/api/comments/10").with(csrf()))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(ownCommentService).delete(EMAIL, 10L);
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundForAMissingMessage() {
        doThrow(new ApiException(DiscussionErrorKind.COMMENT_NOT_FOUND))
                .when(ownCommentService).delete(EMAIL, 10L);

        assertThat(mvc.delete().uri("/api/comments/10").with(csrf()))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("{\"code\": \"COMMENT_NOT_FOUND\", \"args\": {}}");
    }
}
