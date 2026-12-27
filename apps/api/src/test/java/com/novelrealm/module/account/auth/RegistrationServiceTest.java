package com.novelrealm.module.account.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;


import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailSendException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.throttle.AttemptThrottleService;
import com.novelrealm.module.account.user.AuthProviderType;
import com.novelrealm.module.account.user.UserEntity;
import com.novelrealm.module.account.user.UserRepository;
import com.novelrealm.module.account.user.UserResponse;
import com.novelrealm.platform.web.ApiException;

class RegistrationServiceTest {

    private static final String EMAIL = "alice@example.com";
    private static final String PASSWORD = "correct horse";
    private static final String HASH = "hashed";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final WelcomeMailService welcomeMailService = mock(WelcomeMailService.class);
    private final AdminAccessService adminAccessService = mock(AdminAccessService.class);
    private final AttemptThrottleService throttle = mock(AttemptThrottleService.class);
    private final RegistrationService service =
            new RegistrationService(userRepository, passwordEncoder, welcomeMailService, adminAccessService, throttle);

    private final MockHttpServletRequest client = new MockHttpServletRequest();

    @BeforeEach
    void welcomeMailsUnderTheirCap() {
        when(throttle.welcomeMailAllowed()).thenReturn(true);
    }

    @Test
    void registerRefusesAnEmailAlreadyUsed() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("Alice", EMAIL, PASSWORD), client))
                .isInstanceOf(EmailAlreadyUsedException.class)
                .extracting(exception -> ((EmailAlreadyUsedException) exception).code().name())
                .isEqualTo("EMAIL_TAKEN");
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRefusesAPseudoAnotherMemberGoesByOnceStripped() {
        when(userRepository.existsByPseudoIgnoreCase("PhoneTest1")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest(" PhoneTest1 ", EMAIL, PASSWORD), client))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).code().name())
                .isEqualTo("PSEUDO_TAKEN");
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRefusesACaseVariantOfAnEmailAlreadyUsed() {
        RegisterRequest variant = new RegisterRequest("Mallory", " Alice@Example.COM ", PASSWORD);
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> service.register(variant, client))
                .isInstanceOf(EmailAlreadyUsedException.class)
                .extracting(exception -> ((EmailAlreadyUsedException) exception).code().name())
                .isEqualTo("EMAIL_TAKEN");
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerStoresTheEmailInLowercaseWithoutItsSpaces() {
        when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> withId(invocation.getArgument(0)));

        UserResponse response =
                service.register(new RegisterRequest("Alice", " Alice@Example.COM ", PASSWORD), client);

        assertThat(response.email()).isEqualTo(EMAIL);
        verify(welcomeMailService).send(EMAIL, "Alice", null);
    }

    @Test
    void aRegistrationThatLosesARaceOnTheEmailIsRefusedAsAnEmailAlreadyUsed() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false, true);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
        when(userRepository.save(any(UserEntity.class))).thenThrow(new DataIntegrityViolationException("users_email"));

        assertThatThrownBy(() -> service.register(new RegisterRequest("Alice", EMAIL, PASSWORD), client))
                .isInstanceOf(EmailAlreadyUsedException.class);
        verifyNoInteractions(welcomeMailService);
    }

    @Test
    void aViolationThatLeavesTheAddressFreeIsNotReportedAsAnEmailAlreadyUsed() {
        DataIntegrityViolationException tooLong = new DataIntegrityViolationException("value too long");
        when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
        when(userRepository.save(any(UserEntity.class))).thenThrow(tooLong);

        assertThatThrownBy(() -> service.register(new RegisterRequest("Alice", EMAIL, PASSWORD), client))
                .isSameAs(tooLong);
    }

    @Test
    void registerCreatesALocalAccountWithAHashedPasswordAndWelcomesIt() {
        when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> withId(invocation.getArgument(0)));

        UserResponse response = service.register(new RegisterRequest("Alice", EMAIL, PASSWORD), client);

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getLanguage()).isNull();
        assertThat(saved.getValue().getPassword()).isEqualTo(HASH);
        assertThat(response.email()).isEqualTo(EMAIL);
        assertThat(response.provider()).isEqualTo(AuthProviderType.LOCAL);
        verify(welcomeMailService).send(EMAIL, "Alice", null);
    }

    @ParameterizedTest
    @CsvSource({
            "'de, en-GB;q=0.8, fr;q=0.5', en",
            "'fr-CA, en;q=0.8', fr",
            "es-MX,",
            "fr;q=0,"})
    void registrationStoresThePreferredSupportedLanguage(String header, String language) {
        client.addHeader("Accept-Language", header);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> withId(invocation.getArgument(0)));

        UserResponse response = service.register(new RegisterRequest("Alice", EMAIL, PASSWORD), client);

        assertThat(response.language()).isEqualTo(language);
        verify(welcomeMailService).send(EMAIL, "Alice", language);
    }

    @Test
    void aFailedWelcomeMailDoesNotFailTheRegistration() {
        when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> withId(invocation.getArgument(0)));
        doThrow(new MailSendException("down")).when(welcomeMailService).send(EMAIL, "Alice", null);

        UserResponse response = service.register(new RegisterRequest("Alice", EMAIL, PASSWORD), client);

        assertThat(response.id()).isEqualTo(1L);
    }

    @Test
    void anAccountPastTheCapOfTheWelcomeMailsIsCreatedWithoutTheMail() {
        when(throttle.welcomeMailAllowed()).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(HASH);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> withId(invocation.getArgument(0)));

        UserResponse response = service.register(new RegisterRequest("Alice", EMAIL, PASSWORD), client);

        assertThat(response.id()).isEqualTo(1L);
        verifyNoInteractions(welcomeMailService);
    }

    @Test
    void aClientRefusedByTheThrottleCreatesNoAccount() {
        RuntimeException refused = new IllegalStateException("over the limit");
        doThrow(refused).when(throttle).requireRegistrationAllowed(client);

        assertThatThrownBy(() -> service.register(new RegisterRequest("Alice", EMAIL, PASSWORD), client))
                .isSameAs(refused);
        verify(userRepository, never()).save(any());
        verifyNoInteractions(welcomeMailService);
    }

    private static UserEntity withId(UserEntity user) {
        ReflectionTestUtils.setField(user, "id", 1L);

        return user;
    }
}
