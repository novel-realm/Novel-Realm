package com.novelrealm.module.discussion.participant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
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

import com.novelrealm.module.catalog.chapter.ChapterNotFoundException;
import com.novelrealm.module.discussion.mention.ConversationRole;
import com.novelrealm.module.discussion.mention.MentionSuggestionResponse;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;

@WebMvcTest(ChapterMentionController.class)
@Import(SecurityConfig.class)
class ChapterMentionControllerTest {

    private static final String EMAIL = "reader@example.com";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ChapterParticipantService participantService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void anAnonymousCallIsUnauthorized() {
        assertThat(mvc.get().uri("/api/chapters/4/mention-suggestions")).hasStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(participantService);
    }

    @Test
    @WithMockUser(EMAIL)
    void givesTheSuggestionsForTheQueryAndTheMessageAnswered() {
        when(participantService.suggest(EMAIL, 4L, "al", 11L)).thenReturn(List.of(
                new MentionSuggestionResponse(21L, "Alba", "/uploads/avatars/a.png", ConversationRole.REPLIED_AUTHOR),
                new MentionSuggestionResponse(22L, "Alpha", null, null)));

        assertThat(mvc.get().uri("/api/chapters/4/mention-suggestions?q=al&replyTo=11"))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("""
                        [{"id": 21, "pseudo": "Alba", "avatarUrl": "/uploads/avatars/a.png", "role": "REPLIED_AUTHOR"},
                         {"id": 22, "pseudo": "Alpha", "avatarUrl": null, "role": null}]
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void needsNeitherAQueryNorAMessageAnswered() {
        when(participantService.suggest(EMAIL, 4L, null, null)).thenReturn(List.of());

        assertThat(mvc.get().uri("/api/chapters/4/mention-suggestions")).hasStatusOk().bodyJson().isStrictlyEqualTo("[]");
    }

    @Test
    @WithMockUser(EMAIL)
    void anUnknownChapterIsNotFound() {
        when(participantService.suggest(EMAIL, 9L, "al", null)).thenThrow(new ChapterNotFoundException(9L));

        assertThat(mvc.get().uri("/api/chapters/9/mention-suggestions?q=al")).hasStatus(HttpStatus.NOT_FOUND);
    }
}
