package com.novelrealm.module.account.auth;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.module.account.throttle.AttemptThrottleService;
import com.novelrealm.module.account.user.AuthProviderType;
import com.novelrealm.module.account.user.UserEntity;
import com.novelrealm.module.account.user.UserRepository;
import com.novelrealm.module.account.user.UserResponse;
import com.novelrealm.platform.web.ApiException;

/** Creates the accounts: a local one with a hashed password, or a Google one on its first sign-in. */
@Service
class RegistrationService {

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final WelcomeMailService welcomeMailService;
    private final AdminAccessService adminAccessService;
    private final AttemptThrottleService throttle;

    RegistrationService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            WelcomeMailService welcomeMailService,
            AdminAccessService adminAccessService,
            AttemptThrottleService throttle) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.welcomeMailService = welcomeMailService;
        this.adminAccessService = adminAccessService;
        this.throttle = throttle;
    }

    /**
     * @throws EmailAlreadyUsedException when an account already signs in with this email, whatever its case, including
     *     one created by a concurrent registration that the unique index of the email refused
     * @throws ApiException {@code PSEUDO_TAKEN} when a member already goes by this pseudo, whatever its case, including
     *     one who took it in a concurrent registration
     * @throws com.novelrealm.module.account.throttle.TooManyAttemptsException when this client registered too often
     */
    UserResponse register(RegisterRequest request, HttpServletRequest httpRequest) {
        throttle.requireRegistrationAllowed(httpRequest);
        String email = UserEntity.normalizeEmail(request.email());

        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyUsedException(email);
        }

        if (userRepository.existsByPseudoIgnoreCase(request.pseudo())) {
            throw new ApiException(AccountErrorKind.PSEUDO_TAKEN);
        }

        String hashedPassword = passwordEncoder.encode(request.password());

        UserEntity account = new UserEntity(request.pseudo(), email, hashedPassword, AuthProviderType.LOCAL);
        account.setLanguage(registrationLanguage(httpRequest));

        try {
            UserEntity user = createAccount(account);

            return UserResponse.own(user, adminAccessService.isAdmin(user.getEmail()));
        } catch (DataIntegrityViolationException exception) {
            throw takenOr(email, exception);
        }
    }

    private static @Nullable String registrationLanguage(HttpServletRequest request) {
        var headers = Collections.list(request.getHeaders(HttpHeaders.ACCEPT_LANGUAGE));

        if (headers.isEmpty()) {
            return null;
        }

        try {
            var ranges = Locale.LanguageRange.parse(String.join(",", headers));
            Locale selected = Locale.lookup(ranges, List.of(Locale.ENGLISH, Locale.FRENCH));

            return selected == null ? null : selected.getLanguage();
        } catch (IllegalArgumentException malformedHeader) {
            return null;
        }
    }

    /**
     * The account of this Google email, created on its first sign-in without a password, with the Google picture as
     * its avatar. An existing account of the same email, local or Google and whatever its case, is the one signed in.
     */
    UserEntity googleAccount(String email, String pseudo, @Nullable String pictureUrl) {
        return userRepository.findByEmail(email).orElseGet(() -> createGoogleAccount(email, pseudo, pictureUrl));
    }

    /**
     * Two first sign-ins of the same address at once: the one that loses on the unique index signs in the other. A name
     * another member took meanwhile leads to the next free variant of it.
     */
    private UserEntity createGoogleAccount(String email, String pseudo, @Nullable String pictureUrl) {
        while (true) {
            UserEntity user = new UserEntity(freePseudo(UserEntity.normalizePseudo(pseudo)), email, null, AuthProviderType.GOOGLE);
            user.setAvatarUrl(pictureUrl);

            try {
                return createAccount(user);
            } catch (DataIntegrityViolationException exception) {
                var existing = userRepository.findByEmail(email);

                if (existing.isPresent()) {
                    return existing.get();
                }

                if (!UserRepository.pseudoTaken(exception)) {
                    throw exception;
                }
            }
        }
    }

    /** The Google name, or else the first of {@code name-2}, {@code name-3} and so on that no member goes by. */
    private String freePseudo(String pseudo) {
        String candidate = pseudo;

        for (int suffix = 2; userRepository.existsByPseudoIgnoreCase(candidate); suffix++) {
            candidate = pseudo + "-" + suffix;
        }

        return candidate;
    }

    /** A violation that leaves the address and the pseudo free, such as an address longer than its column, stays as it is. */
    private RuntimeException takenOr(String email, DataIntegrityViolationException violation) {
        if (userRepository.existsByEmail(email)) {
            return new EmailAlreadyUsedException(email);
        }

        return UserRepository.pseudoTaken(violation) ? new ApiException(AccountErrorKind.PSEUDO_TAKEN) : violation;
    }

    /** A welcome mail that fails, or that the cap of the welcome mails holds back, does not fail the account. */
    private UserEntity createAccount(UserEntity user) {
        UserEntity saved = userRepository.save(user);

        if (!throttle.welcomeMailAllowed()) {
            log.warn("The cap of the welcome mails is reached: account {} gets none", saved.getId());

            return saved;
        }

        try {
            welcomeMailService.send(saved.getEmail(), saved.getPseudo(), saved.getLanguage());
        } catch (RuntimeException exception) {
            log.warn("Failed to send the welcome email: {}", exception.getMessage());
        }

        return saved;
    }
}
