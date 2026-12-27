package com.novelrealm.module.passage.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.discussion.mention.ConversationRole;
import com.novelrealm.module.discussion.mention.MentionSuggestionResponse;
import com.novelrealm.module.passage.annotation.AnchorRequest;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(PassageMentionController.class)
@Import(SecurityConfig.class)
class PassageMentionControllerTest {

    private static final String EMAIL = "reader@example.com";
    private static final String HASH = "0123456789abcdef";
    private static final String OTHER_HASH = "fedcba9876543210";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private PassageParticipantService participantService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @WithMockUser(EMAIL)
    void givesTheSuggestionsOfTheBlockForTheQueryAndTheCommentAnswered() {
        when(participantService.suggest(EMAIL, 4L, new AnchorRequest(2, null, null, null), "al", 11L)).thenReturn(List.of(
                new MentionSuggestionResponse(21L, "Alba", null, ConversationRole.PASSAGE_COMMENTER)));

        assertThat(mvc.get().uri("/api/chapters/4/passages/2/mention-suggestions?q=al&replyTo=11"))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("""
                        [{"id": 21, "pseudo": "Alba", "avatarUrl": null, "role": "PASSAGE_COMMENTER"}]
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void aBlockOutsideTheChapterIsABadRequest() {
        when(participantService.suggest(EMAIL, 4L, new AnchorRequest(7, null, null, null), null, null))
                .thenThrow(new ApiException(PassageErrorKind.PASSAGE_NOT_IN_CHAPTER));

        assertThat(mvc.get().uri("/api/chapters/4/passages/7/mention-suggestions"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    @WithMockUser(EMAIL)
    void looksThePassageUpByTheHashesOfTheBlockAndOfItsNeighbours() {
        AnchorRequest hashed = new AnchorRequest(2, HASH, null, OTHER_HASH);
        when(participantService.suggest(EMAIL, 4L, hashed, "al", null)).thenReturn(List.of(
                new MentionSuggestionResponse(21L, "Alba", null, ConversationRole.PASSAGE_COMMENTER)));

        assertThat(mvc.get().uri("/api/chapters/4/passages/2/mention-suggestions?q=al&hash=" + HASH
                        + "&next=" + OTHER_HASH))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("[{\"id\": 21}]");
        assertThat(mvc.get().uri("/api/chapters/4/passages/2/mention-suggestions?hash=ABC"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("{\"code\": \"ANCHOR_INVALID\"}");
    }
}
