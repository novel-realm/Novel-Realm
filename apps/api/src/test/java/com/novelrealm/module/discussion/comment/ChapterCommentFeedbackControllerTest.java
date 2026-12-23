package com.novelrealm.module.discussion.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;
import com.novelrealm.module.discussion.reaction.ReactorResponse;
import com.novelrealm.module.discussion.reaction.ReactToCommentRequest;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.discussion.vote.VoteOnCommentRequest;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(controllers = ChapterCommentFeedbackController.class, excludeFilters = @ComponentScan.Filter(
        type = FilterType.REGEX, pattern = "com\\.novelrealm\\.(module\\.account|platform\\.security)\\..*"))
class ChapterCommentFeedbackControllerTest {

    private static final String EMAIL = "reader@example.com";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ChapterCommentFeedbackService feedbackService;

    @Test
    @WithMockUser(EMAIL)
    void togglesAnEmojiOnAMessage() {
        when(feedbackService.react(EMAIL, 10L, new ReactToCommentRequest("🔥", null))).thenReturn(
                new CommentReactionsResponse(10L, List.of(new EmojiTallyResponse("🔥", 2)), List.of("🔥")));

        assertThat(mvc.put().uri("/api/comments/10/reactions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emoji\":\"🔥\"}"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        {"commentId": 10, "reactions": [{"emoji": "🔥", "count": 2}], "myReactions": ["🔥"]}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void listsWhoReactedToAMessage() {
        when(feedbackService.reactors(EMAIL, 10L)).thenReturn(
                List.of(new ReactorResponse("🔥", 3L, "Alice", null, true, false)));

        assertThat(mvc.get().uri("/api/comments/10/reactions"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        [{"emoji": "🔥", "userId": 3, "pseudo": "Alice", "avatarUrl": null, "mine": true, "authorDeleted": false}]
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void votesOnAMessage() {
        when(feedbackService.vote(EMAIL, 10L, new VoteOnCommentRequest(-1, null))).thenReturn(new CommentVotesResponse(10L, 0, 1, -1));

        assertThat(mvc.put().uri("/api/comments/10/vote").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":-1}"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        {"commentId": 10, "likes": 0, "dislikes": 1, "myVote": -1}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void refusesAVoteWithoutDirection() {
        assertThat(mvc.put().uri("/api/comments/10/vote").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verify(feedbackService, never()).vote(anyString(), anyLong(), any());
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundForAReactionOnAMissingMessage() {
        when(feedbackService.react(EMAIL, 10L, new ReactToCommentRequest("🔥", null))).thenThrow(new ApiException(DiscussionErrorKind.COMMENT_NOT_FOUND));

        var result = mvc.put().uri("/api/comments/10/reactions").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"emoji\":\"🔥\"}").exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND).bodyJson()
                .extractingPath("$.code").isEqualTo("COMMENT_NOT_FOUND");
        assertThat(result).bodyJson().extractingPath("$.args").asMap().isEmpty();
    }
}
