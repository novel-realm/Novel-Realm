package com.novelrealm.module.passage.anchor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(AnnotationAnchorController.class)
@Import(SecurityConfig.class)
class AnnotationAnchorControllerTest {

    private static final String EMAIL = "reader@example.com";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AnnotationAnchorService anchorService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    @WithMockUser(EMAIL)
    void givesTheStoredAnchorOfAnAnnotation() {
        when(anchorService.anchor(EMAIL, 12L, false)).thenReturn(new AnnotationAnchorResponse(12L,
                PassageAnnotationKind.COMMENT, 4L, 7L, 3, "0123456789abcdef", null, "fedcba9876543210", 1, null,
                "The block", null, null));

        assertThat(mvc.get().uri("/api/passages/annotations/12/anchor"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        {"annotationId": 12, "kind": "COMMENT", "chapterId": 4, "novelId": 7, "blockIndex": 3,
                         "textHash": "0123456789abcdef", "prevHash": null, "nextHash": "fedcba9876543210",
                         "blockCount": 1, "rangeHash": null, "excerpt": "The block", "novelRef": null,
                         "chapterRef": null}
                        """);
    }

    @Test
    @WithMockUser(EMAIL)
    void answersForbiddenUntilTheReaderRevealsASpoiler() {
        when(anchorService.anchor(EMAIL, 12L, false))
                .thenThrow(new ApiException(PassageErrorKind.ANNOTATION_SPOILER_HIDDEN));
        when(anchorService.anchor(EMAIL, 12L, true)).thenReturn(new AnnotationAnchorResponse(12L,
                PassageAnnotationKind.REACTION, 4L, 7L, 3, "0123456789abcdef", null, null, 1, null, null, null,
                null));

        assertThat(mvc.get().uri("/api/passages/annotations/12/anchor"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().isLenientlyEqualTo("{\"status\": 403, \"code\": \"ANNOTATION_SPOILER_HIDDEN\"}");
        assertThat(mvc.get().uri("/api/passages/annotations/12/anchor?reveal=true"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("{\"kind\": \"REACTION\"}");
    }

    @Test
    @WithMockUser(EMAIL)
    void answersNotFoundForAnAnnotationTheReaderMayNotSee() {
        when(anchorService.anchor(EMAIL, 13L, false))
                .thenThrow(new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND));

        assertThat(mvc.get().uri("/api/passages/annotations/13/anchor"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().isLenientlyEqualTo("{\"code\": \"ANNOTATION_NOT_FOUND\"}");
    }

    @Test
    void refusesAnAnonymousCaller() {
        assertThat(mvc.get().uri("/api/passages/annotations/12/anchor")).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
