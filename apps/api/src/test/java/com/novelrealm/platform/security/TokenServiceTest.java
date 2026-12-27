package com.novelrealm.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.Jwt;

class TokenServiceTest {

    private static final String EMAIL = "alice@example.com";
    private static final String TOKEN = "signed.token.value";
    private static final Instant SESSIONS_START = Instant.parse("2026-12-06T12:00:00.123456Z");
    private static final Instant SESSIONS_RESTART = Instant.parse("2026-12-06T12:00:00.654321Z");

    private final JwtService jwtService = mock(JwtService.class);
    private final TokenService service = new TokenService(
            jwtService,
            new JwtProperties("secret", 3600, "access_token", true, "None"),
            subject -> Optional.of(SESSIONS_RESTART));

    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @Test
    void issueSetsTheTokenCookieAndReturnsTheToken() {
        when(jwtService.generate(EMAIL, SESSIONS_RESTART)).thenReturn(TOKEN);

        String token = service.issue(EMAIL, response);

        assertThat(token).isEqualTo(TOKEN);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
                .contains("access_token=" + TOKEN, "Max-Age=3600", "Path=/", "Secure", "HttpOnly", "SameSite=None");
    }

    @Test
    void refreshSendsTheNewTokenInTheCookieAndTheHeader() {
        when(jwtService.generate(EMAIL, SESSIONS_RESTART)).thenReturn(TOKEN);

        service.refresh(EMAIL, response);

        assertThat(response.getHeader(TokenService.REFRESHED_TOKEN_HEADER)).isEqualTo(TOKEN);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("access_token=" + TOKEN);
    }

    @Test
    void aRenewedTokenKeepsTheSessionsOfTheTokenItRenewsRatherThanThoseReadAgain() {
        Jwt accepted = token().claim(SessionJwtValidator.SESSIONS_CLAIM, SessionJwtValidator.claimOf(SESSIONS_START))
                .build();
        when(jwtService.generate(EMAIL, SESSIONS_START)).thenReturn(TOKEN);

        service.renew(accepted, response);

        assertThat(response.getHeader(TokenService.REFRESHED_TOKEN_HEADER)).isEqualTo(TOKEN);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("access_token=" + TOKEN);
    }

    @Test
    void aTokenFromBeforeTheSessionsClaimIsRenewedForAnAccountStartedAtTheEpoch() {
        when(jwtService.generate(EMAIL, Instant.EPOCH)).thenReturn(TOKEN);

        service.renew(token().build(), response);

        assertThat(response.getHeader(TokenService.REFRESHED_TOKEN_HEADER)).isEqualTo(TOKEN);
    }

    @Test
    void revokeExpiresTheCookie() {
        service.revoke(response);

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("access_token=;", "Max-Age=0");
    }

    private static Jwt.Builder token() {
        Instant issuedAt = Instant.parse("2026-12-06T12:00:00Z");

        return Jwt.withTokenValue("old").header("alg", "HS256").subject(EMAIL).issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(3600));
    }
}
