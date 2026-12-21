package com.novelrealm.module.account.profile;

import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.module.account.throttle.AttemptThrottleService;
import com.novelrealm.module.account.user.AuthProviderType;
import com.novelrealm.module.account.user.UserEntity;
import com.novelrealm.module.account.user.UserNotFoundException;
import com.novelrealm.module.account.user.UserRepository;
import com.novelrealm.module.account.user.UserResponse;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.web.ApiException;

/** The signed-in user's own account: the profile, the password, the pictures, and the deletion of the account. */
@Service
class ProfileService {

    static final int PSEUDO_MIN_LENGTH = 3;
    static final int PSEUDO_MAX_LENGTH = 30;


    private final CommunityPolicyService policy;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService fileStorageService;
    private final AdminAccessService adminAccessService;
    private final ApplicationEventPublisher events;
    private final AttemptThrottleService throttle;

    ProfileService(
            CommunityPolicyService policy,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            FileStorageService fileStorageService,
            AdminAccessService adminAccessService,
            ApplicationEventPublisher events,
            AttemptThrottleService throttle) {
        this.policy = policy;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.fileStorageService = fileStorageService;
        this.adminAccessService = adminAccessService;
        this.events = events;
        this.throttle = throttle;
    }

    @Transactional(readOnly = true)
    UserResponse ownProfile(String email) {
        return ownResponse(ownUser(email));
    }

    /** Applies the fields the request carries and leaves the others; an empty bio clears the bio. */
    @Transactional
    UserResponse updateProfile(String email, UpdateProfileRequest request) {
        UserEntity user = lockedOwnUser(email);

        String language = request.validatedLanguage();

        if (language != null) {
            user.setLanguage(language);
        }

        if (request.pseudo() != null) {
            user.setPseudo(freePseudoOf(user, validPseudo(request.pseudo())));
        }

        if (request.bio() != null) {
            String bio = request.bio().strip();

            if (!bio.isEmpty() && !bio.equals(user.getBio())) policy.record(user.getId(), CommunityPolicyService.Action.PROFILE);

            user.setBio(bio.isEmpty() ? null : bio);
        }

        return ownResponse(user);
    }

    /**
     * Replaces the password and signs every device out, the caller's included: {@link ProfileController} hands the
     * caller a new token.
     *
     * @throws PasswordChangeNotAllowedException when the account is a Google one, without a local password
     * @throws WrongCurrentPasswordException when the current password is wrong
     * @throws com.novelrealm.module.account.throttle.TooManyAttemptsException when the current password was mistyped
     *     too often
     */
    @Transactional
    void changePassword(String email, ChangePasswordRequest request) {
        UserEntity user = lockedOwnUser(email);

        if (user.getProvider() == AuthProviderType.GOOGLE || user.getPassword() == null) {
            throw new PasswordChangeNotAllowedException();
        }

        throttle.requirePasswordCheckAllowed(user.getId());

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new WrongCurrentPasswordException();
        }

        throttle.passwordCheckSucceeded(user.getId());
        user.replacePassword(passwordEncoder.encode(request.newPassword()));
    }

    @Transactional
    UserResponse replaceImage(String email, ProfileImageKind kind, MultipartFile file) {
        UserEntity user = lockedOwnUser(email);
        String previous = kind.urlOf(user);
        policy.record(user.getId(), CommunityPolicyService.Action.PROFILE);
        kind.setUrl(user, fileStorageService.storeImage(file, user.getId(), kind.directory(), kind.maximumMegabytes()));

        if (previous != null) {
            fileStorageService.deleteAfterCommit(previous);
        }

        return ownResponse(user);
    }

    @Transactional
    UserResponse removeImage(String email, ProfileImageKind kind) {
        UserEntity user = lockedOwnUser(email);
        String previous = kind.urlOf(user);

        if (previous != null) {
            fileStorageService.deleteAfterCommit(previous);
        }

        kind.setUrl(user, null);

        return ownResponse(user);
    }

    /**
     * Keep the author of shared content. Flush before the synchronous listeners so they see a deleted account,
     * then preserve exactly the files still attached to its publications.
     */
    @Transactional
    void deleteAccount(String email) {
        Long id = userRepository.lockForDeletion(email).orElseThrow(() -> new UserNotFoundException(email));
        UserEntity user = userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
        user.deleteAccount();
        userRepository.flush();

        events.publishEvent(new AccountDeletedEvent(user.getId()));
        fileStorageService.deleteUnpublishedAfterCommit(user.getId(), userRepository.publishedFiles(user.getId()));
    }

    /**
     * Locks the row before loading it, so that a concurrent change of the same picture waits and then reads the path
     * the other committed, whose file it deletes in turn.
     */
    private UserEntity lockedOwnUser(String email) {
        userRepository.lockWriterByEmail(email);

        return ownUser(email);
    }

    private UserEntity ownUser(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new UserNotFoundException(email));
    }

    private UserResponse ownResponse(UserEntity user) {
        return UserResponse.own(user, adminAccessService.isAdmin(user.getEmail()));
    }

    /**
     * The pseudo {@code pseudo}, unless another member goes by it, whatever its case. The member's own pseudo, or a
     * change of its case, stays free: accounts created before the check may share one, and each profile edit sends it.
     */
    private String freePseudoOf(UserEntity user, String pseudo) {
        boolean ownPseudo = pseudo.equalsIgnoreCase(user.getPseudo());

        if (!ownPseudo && userRepository.existsByPseudoIgnoreCaseAndIdNot(pseudo, user.getId())) {
            throw new ApiException(AccountErrorKind.PSEUDO_TAKEN);
        }

        return pseudo;
    }

    private static String validPseudo(String pseudo) {
        String cleaned = pseudo.strip();

        if (cleaned.length() < PSEUDO_MIN_LENGTH || cleaned.length() > PSEUDO_MAX_LENGTH) {
            throw new InvalidProfileFieldException(AccountErrorKind.PSEUDO_LENGTH,
                    Map.of("min", PSEUDO_MIN_LENGTH, "max", PSEUDO_MAX_LENGTH));
        }

        return cleaned;
    }
}
