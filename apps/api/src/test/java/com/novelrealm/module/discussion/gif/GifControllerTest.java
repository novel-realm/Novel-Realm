package com.novelrealm.module.discussion.gif;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.web.ApiException;

@WebMvcTest(GifController.class)
@Import(SecurityConfig.class)
class GifControllerTest {

    private static final String EMAIL = "alice@example.com";
    private static final int DEFAULT_LIMIT = 24;
    private static final GifPageResponse PAGE = new GifPageResponse(
            List.of(new GifResponse("cat", "https://static.klipy.com/cat.gif", "https://static.klipy.com/cat.jpg",
                    220, 124)),
            "2");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private GifService gifService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void anAnonymousCallIsUnauthorized() {
        assertThat(mvc.get().uri("/api/gifs/featured")).hasStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(gifService);
    }

    @Test
    void availabilityTellsWhetherTheProviderIsConfigured() {
        when(gifService.isAvailable()).thenReturn(true);

        assertThat(mvc.get().uri("/api/gifs/availability").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("{\"available\":true}");
    }

    @Test
    void searchAnswersAPageOfGifs() {
        when(gifService.search("cat", DEFAULT_LIMIT, null)).thenReturn(PAGE);

        assertThat(mvc.get().uri("/api/gifs/search").param("q", "cat").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().isStrictlyEqualTo("""
                        {"results": [{"id": "cat", "url": "https://static.klipy.com/cat.gif",
                                      "previewUrl": "https://static.klipy.com/cat.jpg", "width": 220, "height": 124}],
                         "next": "2"}
                        """);
    }

    @Test
    void featuredPassesTheLimitAndTheCursor() {
        when(gifService.featured(10, "2")).thenReturn(PAGE);

        assertThat(mvc.get().uri("/api/gifs/featured").param("limit", "10").param("pos", "2").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().extractingPath("$.results[0].url").isEqualTo("https://static.klipy.com/cat.gif");
    }

    @Test
    void anUnavailableProviderIsServiceUnavailable() {
        when(gifService.featured(DEFAULT_LIMIT, null))
                .thenThrow(new ApiException(DiscussionErrorKind.GIF_SEARCH_UNAVAILABLE));

        assertThat(mvc.get().uri("/api/gifs/featured").with(user(EMAIL)))
                .hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .bodyJson()
                .isLenientlyEqualTo("{\"status\":503,\"code\": \"GIF_SEARCH_UNAVAILABLE\", \"args\": {}}");
    }
}
