package com.novelrealm.platform.security;

import java.time.Duration;
import java.time.Instant;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/**
 * Carries the token of a signed-in user without a server session: in an httpOnly cookie for the web client, and in the
 * body or a header for the mobile client.
 */
@Service
public class TokenService {

    /**
     * The response header of a token renewed by the sliding expiry. The mobile client swaps its token when it sees it,
     * and reads it under this exact name ({@code AuthInterceptor.REFRESHED_TOKEN_HEADER}).
     */
    static final String REFRESHED_TOKEN_HEADER = "X-Refreshed-Token";

    private static final String COOKIE_PATH = "/";
    private static final String CLEARED_COOKIE_VALUE = "";

    private final JwtService jwtService;
    private final JwtProperties properties;
    private final SessionValidityPort sessions;

    /** The port is resolved at the first token, as in {@link JwtConfig#jwtDecoder}: the filter needs this service. */
    TokenService(JwtService jwtService, JwtProperties properties, @Lazy SessionValidityPort sessions) {
        this.jwtService = jwtService;
        this.properties = properties;
        this.sessions = sessions;
    }

    /**
     * Issues a token for this email, bound to the current sessions of its account, sets it in the cookie, and returns
     * it for the clients that read the body.
     */
    public String issue(String email, HttpServletResponse response) {
        Instant sessionsValidFrom = sessions.sessionsValidFrom(email).orElse(Instant.EPOCH);

        return set(jwtService.generate(email, sessionsValidFrom), response);
    }

    /**
     * Issues a fresh token to a signed-in user, in both transports: the server cannot tell which client calls, and a
     * cookie the mobile client ignores harms nobody.
     */
    public void refresh(String email, HttpServletResponse response) {
        response.setHeader(REFRESHED_TOKEN_HEADER, issue(email, response));
    }

    /**
     * Renews a token the filter has just accepted, bound to the sessions it carries rather than to the account read
     * again: a password change saved in between still refuses the renewed token. A token from before the claim
     * belongs to an account the migration started at the epoch.
     */
    void renew(Jwt jwt, HttpServletResponse response) {
        Instant sessionsValidFrom = SessionJwtValidator.sessionsValidFromOf(jwt).orElse(Instant.EPOCH);
        String token = set(jwtService.generate(SessionJwtValidator.subjectOf(jwt), sessionsValidFrom), response);

        response.setHeader(REFRESHED_TOKEN_HEADER, token);
    }

    /** Clears the token cookie and the security context; the mobile client drops its token itself. */
    public void revoke(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(CLEARED_COOKIE_VALUE, Duration.ZERO).toString());
        SecurityContextHolder.clearContext();
    }

    private String set(String token, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(token, properties.lifetime()).toString());

        return token;
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(properties.cookieName(), value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .sameSite(properties.cookieSameSite())
                .build();
    }
}
