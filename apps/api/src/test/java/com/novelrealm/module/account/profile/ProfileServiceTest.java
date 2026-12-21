package com.novelrealm.module.account.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.account.throttle.AttemptThrottleService;
import com.novelrealm.module.account.user.AuthProviderType;
import com.novelrealm.module.account.user.UserEntity;
import com.novelrealm.module.account.user.UserNotFoundException;
import com.novelrealm.module.account.user.UserRepository;
import com.novelrealm.module.account.user.UserResponse;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.web.ApiException;

class ProfileServiceTest {

    private static final String EMAIL = "alice@example.com";
    private static final String HASH = "hashed";
    private static final String OLD_AVATAR = "/uploads/avatars/old.png";
    private static final String OLD_BANNER = "/uploads/banners/old.png";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final FileStorageService fileStorageService = mock(FileStorageService.class);
    private final AdminAccessService adminAccessService = mock(AdminAccessService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final AttemptThrottleService throttle = mock(AttemptThrottleService.class);
    private final CommunityPolicyService policy = org.mockito.Mockito.mock(CommunityPolicyService.class);
    private final ProfileService service = new ProfileService(policy, userRepository, passwordEncoder, fileStorageService, adminAccessService, events, throttle);

    private final UserEntity user = signedIn(new UserEntity("Alice", EMAIL, HASH, AuthProviderType.LOCAL));

    @Test
    void theOwnProfileTellsWhetherTheUserIsAnAdministrator() {
        when(adminAccessService.isAdmin(EMAIL)).thenReturn(true);

        UserResponse response = service.ownProfile(EMAIL);

        assertThat(response.email()).isEqualTo(EMAIL);
        assertThat(response.admin()).isTrue();
    }

    @Test
    void anUnknownEmailHasNoProfile() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.ownProfile("nobody@example.com"))
                .isInstanceOf(UserNotFoundException.class)
                .extracting(exception -> ((UserNotFoundException) exception).code().name())
                .isEqualTo("USER_NOT_FOUND");
    }

    @Test
    void updateStripsThePseudoAndClearsAnEmptyBio() {
        user.setBio("Old bio");

        UserResponse response = service.updateProfile(EMAIL,
                new UpdateProfileRequest("  Alicia  ", "   ", null));

        assertThat(response.pseudo()).isEqualTo("Alicia");
        assertThat(response.bio()).isNull();
    }

    @Test
    void updateLeavesTheAbsentFieldsAsTheyAre() {
        user.setBio("Bio");

        UserResponse response = service.updateProfile(EMAIL, new UpdateProfileRequest(null, null, null));

        assertThat(response.pseudo()).isEqualTo("Alice");
        assertThat(response.bio()).isEqualTo("Bio");
    }

    @Test
    void updateRefusesAPseudoAnotherMemberGoesByAndKeepsTheOldOne() {
        when(userRepository.existsByPseudoIgnoreCaseAndIdNot(eq("bob"), any())).thenReturn(true);

        assertThatThrownBy(() -> service.updateProfile(EMAIL,
                new UpdateProfileRequest(" bob ", null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).code().name())
                .isEqualTo("PSEUDO_TAKEN");
        assertThat(user.getPseudo()).isEqualTo("Alice");
    }

    @Test
    void updateSavesAnEditThatKeepsTheOwnPseudoEvenWhenAnotherMemberSharesIt() {
        when(userRepository.existsByPseudoIgnoreCaseAndIdNot(eq("Alice"), any())).thenReturn(true);

        UserResponse response = service.updateProfile(EMAIL,
                new UpdateProfileRequest("Alice", "New bio", null));

        assertThat(response.pseudo()).isEqualTo("Alice");
        assertThat(response.bio()).isEqualTo("New bio");
    }

    @Test
    void updateSavesAChangeOfCaseOfTheOwnPseudoEvenWhenAnotherMemberSharesIt() {
        when(userRepository.existsByPseudoIgnoreCaseAndIdNot(eq("ALICE"), any())).thenReturn(true);

        UserResponse response = service.updateProfile(EMAIL,
                new UpdateProfileRequest("ALICE", null, null));

        assertThat(response.pseudo()).isEqualTo("ALICE");
        assertThat(user.getPseudo()).isEqualTo("ALICE");
    }

    @Test
    void updateRefusesAPseudoTooShortOnceStripped() {
        assertThatThrownBy(() -> service.updateProfile(EMAIL,
                new UpdateProfileRequest("  ab  ", null, null)))
                .isInstanceOf(InvalidProfileFieldException.class)
                .extracting(exception -> ((InvalidProfileFieldException) exception).code().name())
                .isEqualTo("PSEUDO_LENGTH");
    }

    @Test
    void changePasswordStoresTheNewHashWhenTheCurrentPasswordMatches() {
        when(passwordEncoder.matches("current", HASH)).thenReturn(true);
        when(passwordEncoder.encode("brand new password")).thenReturn("new hash");

        service.changePassword(EMAIL, new ChangePasswordRequest("current", "brand new password"));

        assertThat(user.getPassword()).isEqualTo("new hash");
        verify(throttle).passwordCheckSucceeded(1L);
    }

    @Test
    void changePasswordEndsTheSessionsOfEveryDevice() {
        Instant before = Instant.now();
        when(passwordEncoder.matches("current", HASH)).thenReturn(true);

        service.changePassword(EMAIL, new ChangePasswordRequest("current", "brand new password"));

        assertThat(user.getSessionsValidFrom()).isAfterOrEqualTo(before);
    }

    @Test
    void changePasswordRefusesAWrongCurrentPassword() {
        ChangePasswordRequest guess = new ChangePasswordRequest("wrong", "brand new password");
        Instant sessionsValidFrom = user.getSessionsValidFrom();
        when(passwordEncoder.matches("wrong", HASH)).thenReturn(false);

        assertThatThrownBy(() -> service.changePassword(EMAIL, guess))
                .isInstanceOf(WrongCurrentPasswordException.class);
        assertThat(user.getPassword()).isEqualTo(HASH);
        assertThat(user.getSessionsValidFrom()).isEqualTo(sessionsValidFrom);
        verify(throttle).requirePasswordCheckAllowed(1L);
        verify(throttle, never()).passwordCheckSucceeded(anyLong());
    }

    @Test
    void changePasswordChecksNoPasswordOnceTheThrottleRefusesTheAccount() {
        RuntimeException refused = new IllegalStateException("over the limit");
        doThrow(refused).when(throttle).requirePasswordCheckAllowed(1L);

        assertThatThrownBy(() -> service.changePassword(EMAIL, new ChangePasswordRequest("guess", "a new password")))
                .isSameAs(refused);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void changePasswordRefusesAGoogleAccount() {
        signedIn(new UserEntity("Google", EMAIL, null, AuthProviderType.GOOGLE));

        assertThatThrownBy(() -> service.changePassword(EMAIL, new ChangePasswordRequest("any", "brand new password")))
                .isInstanceOf(PasswordChangeNotAllowedException.class);
    }

    @Test
    void replacingTheAvatarStoresTheNewFileAndDeletesTheOldOne() {
        user.setAvatarUrl(OLD_AVATAR);
        MockMultipartFile file = new MockMultipartFile("file", new byte[] {1});
        when(fileStorageService.storeImage(file, 1L, "avatars", 2)).thenReturn("/uploads/avatars/new.png");

        UserResponse response = service.replaceImage(EMAIL, ProfileImageKind.AVATAR, file);

        assertThat(response.avatarUrl()).isEqualTo("/uploads/avatars/new.png");
        assertThat(user.getAvatarUrl()).isEqualTo("/uploads/avatars/new.png");
        InOrder lockFirst = inOrder(userRepository);
        lockFirst.verify(userRepository).lockWriterByEmail(EMAIL);
        lockFirst.verify(userRepository).findByEmail(EMAIL);
        verify(fileStorageService).deleteAfterCommit(OLD_AVATAR);
    }

    @Test
    void replacingTheBannerStoresTheNewFileAndDeletesTheOldOne() {
        user.setBannerUrl(OLD_BANNER);
        MockMultipartFile file = new MockMultipartFile("file", new byte[] {1});
        when(fileStorageService.storeImage(file, 1L, "banners", 4)).thenReturn("/uploads/banners/new.png");

        UserResponse response = service.replaceImage(EMAIL, ProfileImageKind.BANNER, file);

        assertThat(response.bannerUrl()).isEqualTo("/uploads/banners/new.png");
        verify(fileStorageService).deleteAfterCommit(OLD_BANNER);
    }

    @Test
    void removingThePicturesClearsTheirUrlsAndDeletesTheirFiles() {
        user.setAvatarUrl(OLD_AVATAR);
        user.setBannerUrl(OLD_BANNER);

        assertThat(service.removeImage(EMAIL, ProfileImageKind.AVATAR).avatarUrl()).isNull();
        assertThat(service.removeImage(EMAIL, ProfileImageKind.BANNER).bannerUrl()).isNull();
        assertThat(user.getAvatarUrl()).isNull();
        assertThat(user.getBannerUrl()).isNull();
        verify(userRepository, times(2)).lockWriterByEmail(EMAIL);
        verify(fileStorageService).deleteAfterCommit(OLD_AVATAR);
        verify(fileStorageService).deleteAfterCommit(OLD_BANNER);
    }

    @Test
    void deletingTheAccountKeepsAnAuthorAndItsPublishedFiles() {
        user.setAvatarUrl(OLD_AVATAR);
        user.setBannerUrl(OLD_BANNER);

        List<String> files = List.of("/uploads/posts/u1-photo.png");
        when(userRepository.lockForDeletion(EMAIL)).thenReturn(Optional.of(1L));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.publishedFiles(1L)).thenReturn(files);

        service.deleteAccount(EMAIL);

        assertThat(user.isDeleted()).isTrue();
        assertThat(user.getAvatarUrl()).isNull();
        assertThat(user.getBannerUrl()).isNull();
        verify(userRepository).flush();
        verify(events).publishEvent(new AccountDeletedEvent(1L));
        verify(fileStorageService).deleteUnpublishedAfterCommit(1L, files);
        verifyNoMoreInteractions(fileStorageService);
    }

    private UserEntity signedIn(UserEntity signedIn) {
        ReflectionTestUtils.setField(signedIn, "id", 1L);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(signedIn));

        return signedIn;
    }
}
