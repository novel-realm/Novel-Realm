package com.novelrealm.module.account.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.novelrealm.module.account.throttle.TooManyAttemptsException;
import com.novelrealm.module.account.user.AuthProviderType;
import com.novelrealm.module.account.user.UserResponse;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    private static final String EMAIL = "alice@example.com";
    private static final String PASSWORD = "correct horse";
    private static final String CREDENTIALS = "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}";
    private static final String REGISTRATION =
            "{\"pseudo\":\"Alice\",\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}";
    private static final UserResponse OWN = new UserResponse(
            1L, "Alice", EMAIL, null, null, null, null, AuthProviderType.LOCAL,
            Instant.parse("2026-01-01T00:00:00Z"), false);

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private RegistrationService registrationService;

    @MockitoBean
    private AuthenticationService authenticationService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private AuthenticationSuccessHandler googleSignIn;

    @Test
    void registerCreatesTheAccount() {
        when(registrationService.register(eq(new RegisterRequest("Alice", EMAIL, PASSWORD)), any())).thenReturn(OWN);

        assertThat(mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTRATION))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("{\"pseudo\":\"Alice\",\"email\":\"alice@example.com\"}");
    }

    @Test
    void registerAnswersTheMessageOfEachInvalidField() {
        String body = "{\"pseudo\":\"Al\",\"email\":\"not an email\",\"password\":\"short\"}";

        assertThat(mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
        verifyNoInteractions(registrationService);
    }

    @Test
    void registerRefusesAnEmailLongerThanItsColumn() {
        String domain = String.join(".", "b".repeat(63), "c".repeat(63), "d".repeat(50), "e".repeat(20), "com");
        String email = "a".repeat(64) + "@" + domain;
        String body = "{\"pseudo\":\"Alice\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";

        assertThat(mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
        verifyNoInteractions(registrationService);
    }

    @Test
    void registerWithAnEmailAlreadyUsedIsAConflict() {
        when(registrationService.register(any(), any())).thenThrow(new EmailAlreadyUsedException(EMAIL));

        assertThat(mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(REGISTRATION))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .isLenientlyEqualTo("{\"status\":409,\"code\":\"EMAIL_TAKEN\"}");
    }

    @Test
    void loginReturnsTheUserFieldsAtTheRootBesideTheToken() {
        when(authenticationService.login(eq(new LoginRequest(EMAIL, PASSWORD)), any(), any()))
                .thenReturn(new LoginResponse(OWN, "signed.token"));

        assertThat(mvc.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(CREDENTIALS))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"email\":\"alice@example.com\",\"token\":\"signed.token\"}")
                .doesNotHavePath("$.user");
    }

    @Test
    void loginWithWrongCredentialsIsUnauthorized() {
        when(authenticationService.login(any(), any(), any())).thenThrow(new InvalidCredentialsException());

        assertThat(mvc.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(CREDENTIALS))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson().isLenientlyEqualTo("{\"status\":401,\"code\":\"INVALID_CREDENTIALS\"}");
    }

    @Test
    void registerAcceptsAPasswordOfExactlyTheBytesBcryptHashes() {
        when(registrationService.register(any(), any())).thenReturn(OWN);

        assertThat(register("a".repeat(72))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void registerRefusesAPasswordLongerThanBcryptHashesInsteadOfFailing() {
        assertThat(register("a".repeat(100))).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("PASSWORD_TOO_LONG");
        assertThat(register("é".repeat(40))).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("PASSWORD_TOO_LONG");
        verifyNoInteractions(registrationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"plume-et-encre", " Plume-et-Encre "})
    void registerRefusesThePasswordAsThePseudoEveryMemberReads(String pseudo) {
        String body = "{\"pseudo\":\"%s\",\"email\":\"%s\",\"password\":\"plume-et-encre\"}".formatted(pseudo, EMAIL);

        assertThat(mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson()
                .isLenientlyEqualTo("{\"violations\":[{\"field\":\"pseudo\",\"code\":\"PSEUDO_IS_PASSWORD\"}]}");
        verifyNoInteractions(registrationService);
    }

    @Test
    void aSignInOverItsLimitAnswersTooManyRequestsWithTheDelay() {
        when(authenticationService.login(any(), any(), any()))
                .thenThrow(new TooManyAttemptsException(Duration.ofMinutes(14)));

        assertThat(mvc.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(CREDENTIALS))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasHeader(HttpHeaders.RETRY_AFTER, "840")
                .bodyJson()
                .isLenientlyEqualTo("{\"status\":429,\"code\":\"TOO_MANY_ATTEMPTS\",\"args\":{\"minutes\":\"14\"}}");
    }

    @Test
    void logoutNeedsNoAuthenticationAndRevokesTheToken() {
        assertThat(mvc.post().uri("/api/auth/logout")).hasStatus(HttpStatus.NO_CONTENT);

        verify(tokenService).revoke(any(), any());
    }

    private MvcTestResult register(String password) {
        String body = "{\"pseudo\":\"Alice\",\"email\":\"" + EMAIL + "\",\"password\":\"" + password + "\"}";

        return mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }
}
