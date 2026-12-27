package com.novelrealm.module.passage.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;
import com.novelrealm.module.discussion.reaction.ReactToCommentRequest;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.discussion.vote.VoteOnCommentRequest;
import com.novelrealm.module.passage.annotation.AnchorRequest;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(PassageCommentController.class)
@Import(SecurityConfig.class)
class PassageCommentControllerTest {

    private static final String EMAIL = "reader@example.com";
    private static final PassageCommentResponse COMMENT = new PassageCommentResponse(
            10L, 3L, "reader", null, "Wow", true, true, Instant.parse("2026-12-01T00:00:00Z"), List.of(), null, null,
            null, null, null, List.of(), List.of(), 0L, 0L, 0, List.of(), false, false, false);

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private PassageThreadService threadService;

    @MockitoBean
    private OwnPassageCommentService edits;

    @MockitoBean
    private PassageCommentService commentService;

    @MockitoBean
    private PassageCommentFeedbackService feedbackService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private AuthenticationSuccessHandler googleSignIn;

    @Test
    @WithMockUser(EMAIL)
    void givesTheThreadOfABlock() {
        when(threadService.thread(EMAIL, 4L, new AnchorRequest(2, null, null, null))).thenReturn(List.of(COMMENT));

        assertThat(mvc.get().uri("/api/chapters/4/passages/2/comments"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        [{"id": 10, "userId": 3, "pseudo": "reader", "avatarUrl": null, "body": "Wow",
                          "spoiler": true, "mine": true, "authorDeleted": false, "deleted": false, "edited": false,
                          "createdAt": "2026-12-01T00:00:00Z", "mentions": [],
                          "gifUrl": null, "gifPreviewUrl": null, "gifId": null, "gifWidth": null, "gifHeight": null,
                          "reactions": [], "myReactions": [],
                          "likes": 0, "dislikes": 0, "myVote": 0, "replies": []}]
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void postsACommentOnABlockWithoutSpoilerWhenTheFieldIsLeftOut() {
        CreatePassageCommentRequest unhashed = new CreatePassageCommentRequest(
                2, "Wow", null, null, null, null, null, null, null, null, null, null, null, null);
        when(commentService.comment(EMAIL, 4L, null, unhashed)).thenReturn(COMMENT);

        assertThat(mvc.post().uri("/api/chapters/4/passages/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIndex\":2,\"body\":\"Wow\"}"))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("{\"id\": 10, \"body\": \"Wow\"}");
    }

    @Test
    @WithMockUser(EMAIL)
    void looksTheThreadUpByTheHashesOfTheBlockAndOfItsNeighbours() {
        String hash = "0123456789abcdef";
        when(threadService.thread(EMAIL, 4L, new AnchorRequest(2, hash, hash, null))).thenReturn(List.of(COMMENT));

        assertThat(mvc.get().uri("/api/chapters/4/passages/2/comments?hash=" + hash + "&prev=" + hash))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("[{\"id\": 10}]");
        assertThat(mvc.get().uri("/api/chapters/4/passages/2/comments?prev=" + hash))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("{\"code\": \"ANCHOR_INVALID\"}");
    }

    @Test
    @WithMockUser(EMAIL)
    void refusesAnExcerptLongerThanTheExcerptKept() {
        MvcTestResult refused = mvc.post().uri("/api/chapters/4/passages/comments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"blockIndex\":2,\"body\":\"Wow\",\"excerpt\":\"" + "x".repeat(151) + "\"}")
                .exchange();

        assertThat(refused).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("EXCERPT_TOO_LONG");
        assertThat(refused).bodyJson().extractingPath("$.violations[0].args.max").isEqualTo("150");

        verify(commentService, never()).comment(any(), any(), any(), any());
    }

    @Test
    @WithMockUser(EMAIL)
    void refusesACommentWithoutBlock() {
        assertThat(mvc.post().uri("/api/chapters/4/passages/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Wow\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verify(commentService, never()).comment(any(), any(), any(), any());
    }

    @Test
    @WithMockUser(EMAIL)
    void reactsToAPassageComment() {
        when(feedbackService.react(EMAIL, 10L, new ReactToCommentRequest("🔥", null))).thenReturn(
                new CommentReactionsResponse(10L, List.of(new EmojiTallyResponse("🔥", 1)), List.of("🔥")));

        assertThat(mvc.put().uri("/api/passages/comments/10/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emoji\":\"🔥\"}"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        {"commentId": 10, "reactions": [{"emoji": "🔥", "count": 1}], "myReactions": ["🔥"]}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void votesOnAPassageComment() {
        when(feedbackService.vote(EMAIL, 10L, new VoteOnCommentRequest(1, null))).thenReturn(new CommentVotesResponse(10L, 1, 0, 1));

        assertThat(mvc.put().uri("/api/passages/comments/10/vote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":1}"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("{\"commentId\": 10, \"likes\": 1, \"dislikes\": 0, \"myVote\": 1}");
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundForAReactionOnAMissingComment() {
        when(feedbackService.react(EMAIL, 10L, new ReactToCommentRequest("🔥", null))).thenThrow(new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND));

        assertThat(mvc.put().uri("/api/passages/comments/10/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emoji\":\"🔥\"}"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("{\"status\": 404, \"code\": \"ANNOTATION_NOT_FOUND\", \"args\": {}}");
    }

    @Test
    @WithMockUser(EMAIL)
    void deletesAnAnnotationOfTheReader() {
        assertThat(mvc.delete().uri("/api/passages/annotations/10"))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(commentService).delete(EMAIL, 10L);
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundForTheAnnotationOfAnotherReader() {
        doThrow(new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND)).when(commentService).delete(EMAIL, 10L);

        assertThat(mvc.delete().uri("/api/passages/annotations/10"))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void refusesAnAnonymousReader() {
        assertThat(mvc.get().uri("/api/chapters/4/passages/2/comments"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
