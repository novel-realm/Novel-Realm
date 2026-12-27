package com.novelrealm.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The security chain and the token filter around a stream of server-sent events: the token opens the stream, from the
 * header of the app or the cookie of the web site, and the async dispatch that ends it passes. Nothing else opens: a
 * request without a token, the error page included, stays out. MockMvc runs the async dispatch on the thread of the
 * request, which still holds its security context; {@code EventStreamGateTest} runs it on the real server.
 */
@WebMvcTest(SecurityConfigTest.StreamController.class)
@Import({SecurityConfig.class, SecurityConfigTest.StreamController.class})
class SecurityConfigTest {

    private static final String STREAM = "/api/test/stream";
    private static final String EMAIL = "alice@example.com";
    private static final String TOKEN = "alice.token";
    private static final String COOKIE = "access_token";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private StreamController streams;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenService tokenService;

    @BeforeEach
    void signIn() {
        Instant now = Instant.now();

        when(jwtService.decode(TOKEN)).thenReturn(Jwt.withTokenValue(TOKEN)
                .header("alg", "HS256")
                .subject(EMAIL)
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofHours(1)))
                .build());
        streams.open.clear();
        streams.names.clear();
    }

    @Test
    void theAppReceivesItsStreamToItsEndWithItsBearerToken() throws Exception {
        String received = streamToItsEnd(get(STREAM).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN));

        assertThat(received).isEqualTo("data: " + EMAIL + "\n\n");
    }

    @Test
    void theWebSiteReceivesItsStreamToItsEndWithItsCookie() throws Exception {
        String received = streamToItsEnd(get(STREAM).cookie(new Cookie(COOKIE, TOKEN)));

        assertThat(received).isEqualTo("data: " + EMAIL + "\n\n");
    }

    @Test
    void aStreamWithoutATokenIsUnauthorized() throws Exception {
        MvcResult result = mvc.perform(get(STREAM).accept(MediaType.TEXT_EVENT_STREAM)).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(result.getRequest().isAsyncStarted()).isFalse();
        assertThat(streams.open).isEmpty();
    }

    @Test
    void theErrorPageAskedDirectlyWithoutATokenStaysClosed() throws Exception {
        MvcResult result = mvc.perform(get("/error")).andReturn();

        assertThat(result.getResponse().getStatus()).isNotEqualTo(HttpStatus.OK.value());
    }

    /** Opens the stream, sends one event, completes it, and runs the async dispatch that ends the request. */
    private String streamToItsEnd(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult started = mvc.perform(request.accept(MediaType.TEXT_EVENT_STREAM)).andReturn();
        assertThat(started.getRequest().isAsyncStarted()).isTrue();

        SseEmitter emitter = streams.open.getFirst();
        emitter.send(SseEmitter.event().data(streams.names.getFirst()));
        emitter.complete();

        MvcResult ended = mvc.perform(asyncDispatch(started)).andReturn();

        assertThat(ended.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());

        return ended.getResponse().getContentAsString();
    }

    /** A stream that waits for the test to write to it, named after the user the token authenticated. */
    @RestController
    static class StreamController {

        private final List<SseEmitter> open = new CopyOnWriteArrayList<>();
        private final List<String> names = new CopyOnWriteArrayList<>();

        @GetMapping(path = STREAM, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter stream(Authentication authentication) {
            SseEmitter emitter = new SseEmitter();
            open.add(emitter);
            names.add(authentication.getName());

            return emitter;
        }
    }
}
