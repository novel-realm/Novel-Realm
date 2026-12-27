package com.novelrealm.module.account.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;

@WebMvcTest(UserController.class)
@Import(SecurityConfig.class)
class UserControllerTest {

    private static final String EMAIL = "alice@example.com";
    private static final UserResponse BOB = new UserResponse(
            2L, "Bob", null, null, "Bio", null, null, AuthProviderType.LOCAL,
            Instant.parse("2026-01-01T00:00:00Z"), false);

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @Test
    void anAnonymousCallIsUnauthorized() {
        assertThat(mvc.get().uri("/api/users/2")).hasStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(userService);
    }

    @Test
    void theWholeMemberListIsNotServed() {
        assertThat(mvc.get().uri("/api/users").with(user(EMAIL))).hasStatus(HttpStatus.NOT_FOUND);

        verifyNoInteractions(userService);
    }

    @Test
    void findByIdReturnsThePublicProfile() {
        when(userService.publicProfile(EMAIL, 2L)).thenReturn(BOB);

        assertThat(mvc.get().uri("/api/users/2").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("{\"id\":2,\"pseudo\":\"Bob\",\"bio\":\"Bio\",\"provider\":\"LOCAL\"}");
    }

    @Test
    void anUnknownUserIsNotFound() {
        when(userService.publicProfile(EMAIL, 99L)).thenThrow(new UserNotFoundException(99L));

        assertThat(mvc.get().uri("/api/users/99").with(user(EMAIL)))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .isLenientlyEqualTo("{\"status\":404,\"code\":\"USER_NOT_FOUND\"}");
    }

    @Test
    void searchSuggestsUsersForTheRequester() {
        when(userService.search(EMAIL, "ali")).thenReturn(List.of(new UserSearchResponse(2L, "Alicia", null)));

        assertThat(mvc.get().uri("/api/users/search").param("q", "ali").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("[{\"id\":2,\"pseudo\":\"Alicia\"}]")
                .doesNotHavePath("$[0].email");
    }
}
