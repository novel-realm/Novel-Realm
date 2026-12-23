package com.novelrealm.module.account.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.novelrealm.module.account.throttle.TooManyAttemptsException;
import com.novelrealm.module.account.user.AuthProviderType;
import com.novelrealm.module.account.user.UserNotFoundException;
import com.novelrealm.module.account.user.UserResponse;
import com.novelrealm.platform.security.JwtService;
import com.novelrealm.platform.security.SecurityConfig;
import com.novelrealm.platform.security.TokenService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

@WebMvcTest(ProfileController.class)
@Import(SecurityConfig.class)
class ProfileControllerTest {

    private static final String EMAIL = "alice@example.com";
    private static final UserResponse OWN = new UserResponse(
            1L, "Alice", EMAIL, null, "Bio", "/uploads/avatars/a.png", null, AuthProviderType.LOCAL,
            Instant.parse("2026-01-01T00:00:00Z"), true);

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ProfileService profileService;

    @MockitoBean
    private TokenService tokenService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private AuthenticationSuccessHandler googleSignIn;

    @Test
    void anAnonymousCallIsUnauthorized() {
        assertThat(mvc.get().uri("/api/users/me")).hasStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(profileService);
    }

    @Test
    void meReturnsTheOwnProfileOfTheSignedInUser() {
        when(profileService.ownProfile(EMAIL)).thenReturn(OWN);

        assertThat(mvc.get().uri("/api/users/me").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"id\":1,\"email\":\"alice@example.com\",\"provider\":\"LOCAL\",\"admin\":true}");
    }

    @Test
    void theOwnProfileOfAnAccountDeletedMeanwhileIsNotFound() {
        when(profileService.ownProfile(EMAIL)).thenThrow(new UserNotFoundException(EMAIL));

        assertThat(mvc.get().uri("/api/users/me").with(user(EMAIL))).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void anInvalidProfileUpdateAnswersTheMessageOfEachField() {
        String body = "{\"bio\":\"" + "x".repeat(281) + "\"}";

        assertThat(mvc.patch().uri("/api/users/me").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("BIO_TOO_LONG");
        verifyNoInteractions(profileService);
    }

    @Test
    void aPseudoTooShortOnceCleanedIsABadRequest() {
        assertThat(mvc.patch().uri("/api/users/me").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pseudo\":\"  ab   \"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("PSEUDO_LENGTH");
        verifyNoInteractions(profileService);
    }

    @Test
    void aProfileUpdateReturnsTheUpdatedProfile() {
        when(profileService.updateProfile(eq(EMAIL), any())).thenReturn(OWN);

        assertThat(mvc.patch().uri("/api/users/me").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pseudo\":\"Alice\"}"))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("{\"pseudo\":\"Alice\"}");
    }

    @Test
    void theAutomaticLibraryUpdateAnOlderAppStillSendsIsLeftToThePhone() {
        UpdateProfileRequest withoutTheSetting = new UpdateProfileRequest("Alice", null, null);
        when(profileService.updateProfile(EMAIL, withoutTheSetting)).thenReturn(OWN);

        assertThat(mvc.patch().uri("/api/users/me").with(user(EMAIL)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pseudo\":\"Alice\",\"autoLibraryUpdate\":true}"))
                .hasStatusOk()
                .bodyJson().doesNotHavePath("$.autoLibraryUpdate");
        verify(profileService).updateProfile(EMAIL, withoutTheSetting);
    }

    @Test
    void aPasswordChangeAnswersNoContent() {
        assertThat(mvc.put().uri("/api/users/me/password").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"current\",\"newPassword\":\"brand new password\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(profileService).changePassword(EMAIL, new ChangePasswordRequest("current", "brand new password"));
        verify(tokenService).refresh(eq(EMAIL), any());
    }

    @Test
    void aNewPasswordLongerThanBcryptHashesIsRefusedInsteadOfFailing() {
        String body = "{\"currentPassword\":\"current\",\"newPassword\":\"" + "é".repeat(40) + "\"}";

        assertThat(mvc.put().uri("/api/users/me/password").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.violations[0].code").isEqualTo("PASSWORD_TOO_LONG");
        verifyNoInteractions(profileService);
    }

    @Test
    void aPasswordCheckOverItsLimitAnswersTooManyRequests() {
        ChangePasswordRequest guess = new ChangePasswordRequest("guess", "brand new password");
        doThrow(new TooManyAttemptsException(Duration.ofMinutes(15))).when(profileService).changePassword(EMAIL, guess);

        assertThat(mvc.put().uri("/api/users/me/password").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"guess\",\"newPassword\":\"brand new password\"}"))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasHeader(HttpHeaders.RETRY_AFTER, "900");
        verify(tokenService, never()).refresh(any(), any());
    }

    @Test
    void aGoogleAccountCannotChangeItsPassword() {
        doThrow(new PasswordChangeNotAllowedException())
                .when(profileService).changePassword(EMAIL, new ChangePasswordRequest("current", "brand new password"));

        assertThat(mvc.put().uri("/api/users/me/password").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"current\",\"newPassword\":\"brand new password\"}"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .isLenientlyEqualTo(
                        "{\"code\":\"PASSWORD_MANAGED_BY_GOOGLE\"}");
    }

    @Test
    void aWrongCurrentPasswordIsForbiddenRatherThanUnauthorized() {
        doThrow(new WrongCurrentPasswordException())
                .when(profileService).changePassword(EMAIL, new ChangePasswordRequest("wrong", "brand new password"));

        assertThat(mvc.put().uri("/api/users/me/password").with(user(EMAIL))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong\",\"newPassword\":\"brand new password\"}"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .isLenientlyEqualTo("{\"code\":\"WRONG_CURRENT_PASSWORD\"}");
    }

    @Test
    void deletingTheAccountSignsTheClientOut() {
        assertThat(mvc.delete().uri("/api/users/me").with(user(EMAIL))).hasStatus(HttpStatus.NO_CONTENT);

        verify(profileService).deleteAccount(EMAIL);
        verify(tokenService).revoke(any(), any());
    }

    @Test
    void anUploadedAvatarReturnsTheUpdatedProfile() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[] {1});
        when(profileService.replaceImage(eq(EMAIL), eq(ProfileImageKind.AVATAR), any())).thenReturn(OWN);

        assertThat(mvc.post().uri("/api/users/me/avatar").multipart().file(file).with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("{\"avatarUrl\":\"/uploads/avatars/a.png\"}");
    }

    @Test
    void aRefusedBannerIsABadRequest() {
        MockMultipartFile file = new MockMultipartFile("file", "b.gif", "image/gif", new byte[] {1});
        when(profileService.replaceImage(eq(EMAIL), eq(ProfileImageKind.BANNER), any()))
                .thenThrow(new ApiException(Platform.UPLOAD_UNSUPPORTED_FORMAT));

        assertThat(mvc.post().uri("/api/users/me/banner").multipart().file(file).with(user(EMAIL)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .isLenientlyEqualTo("{\"code\":\"UPLOAD_UNSUPPORTED_FORMAT\",\"args\":{}}");
    }

    @Test
    void removingThePicturesReturnsTheUpdatedProfile() {
        when(profileService.removeImage(EMAIL, ProfileImageKind.AVATAR)).thenReturn(OWN);
        when(profileService.removeImage(EMAIL, ProfileImageKind.BANNER)).thenReturn(OWN);

        assertThat(mvc.delete().uri("/api/users/me/avatar").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("{\"email\":\"alice@example.com\"}");
        assertThat(mvc.delete().uri("/api/users/me/banner").with(user(EMAIL)))
                .hasStatusOk()
                .bodyJson().isLenientlyEqualTo("{\"email\":\"alice@example.com\"}");
    }
}
