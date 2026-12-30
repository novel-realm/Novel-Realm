package com.novelrealm.module.account.supervision;

import java.security.SecureRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.module.account.user.AuthProviderType;
import com.novelrealm.module.account.user.PseudoService;
import com.novelrealm.module.account.user.UserEntity;
import com.novelrealm.module.account.user.UserNotFoundException;
import com.novelrealm.module.account.user.UserRepository;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.web.ApiException;

/** Changes the account of a member in the name of the team. An administrator is never the target. */
@Service
@Transactional
public class MemberSupervisionService {

    private static final int TEMPORARY_PASSWORD_LENGTH = 12;

    /** Without 0, O, 1, I, L, i, l and o: the password is read on a screen and typed on a phone. */
    private static final String PASSWORD_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";

    private final SupervisedAccountService accounts;
    private final PseudoService pseudos;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService files;
    private final JdbcClient jdbc;
    private final SecureRandom random = new SecureRandom();

    MemberSupervisionService(
            SupervisedAccountService accounts,
            PseudoService pseudos,
            UserRepository users,
            PasswordEncoder passwordEncoder,
            FileStorageService files,
            JdbcClient jdbc) {
        this.accounts = accounts;
        this.pseudos = pseudos;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.files = files;
        this.jdbc = jdbc;
    }

    /** Whether the team can do nothing about this member. */
    @Transactional(readOnly = true)
    public boolean isAdministrator(long memberId) {
        return accounts.isAdministrator(memberId);
    }

    /**
     * Lets the team act on what a member wrote, even once their account is closed.
     *
     * @throws ApiException {@code ADMIN_PROTECTED} for an administrator
     */
    @Transactional(readOnly = true)
    public void requireUnprotectedAuthor(long memberId) {
        if (accounts.isAdministrator(memberId)) {
            throw new ApiException(AccountErrorKind.ADMIN_PROTECTED);
        }
    }

    /** Renames a member and gives their former pseudo. */
    public String rename(long memberId, String pseudo) {
        UserEntity user = accounts.requireUnprotected(memberId);
        String former = user.getPseudo();
        pseudos.rename(user, pseudo);

        return former;
    }

    /**
     * Replaces the password by a random one, given once, and signs every device out.
     *
     * @throws ApiException {@code PASSWORD_MANAGED_BY_GOOGLE} for an account without a password
     */
    public String resetPassword(long memberId) {
        UserEntity user = accounts.requireUnprotected(memberId);

        if (user.getProvider() == AuthProviderType.GOOGLE || user.getPassword() == null) {
            throw new ApiException(AccountErrorKind.PASSWORD_MANAGED_BY_GOOGLE);
        }

        String password = temporaryPassword();
        user.replacePassword(passwordEncoder.encode(password));
        users.flush();

        return password;
    }

    /** Clears the biography and the pictures; their files stay until {@link #forgetProfile} so that an undo finds them. */
    public ClearedProfileProjection clearProfile(long memberId) {
        UserEntity user = accounts.requireUnprotected(memberId);
        var former = new ClearedProfileProjection(user.getBio(), user.getAvatarUrl(), user.getBannerUrl());
        user.setBio(null);
        user.setAvatarUrl(null);
        user.setBannerUrl(null);
        users.flush();

        return former;
    }

    /** Puts back what the member has not filled again since. */
    public void restoreProfile(long memberId, ClearedProfileProjection former) {
        UserEntity user = accounts.require(memberId);

        if (user.getBio() == null) user.setBio(former.bio());

        if (user.getAvatarUrl() == null) user.setAvatarUrl(former.avatarUrl());

        if (user.getBannerUrl() == null) user.setBannerUrl(former.bannerUrl());

        users.flush();
    }

    /** Deletes the files of a cleared profile that no profile and no publication shows. */
    public void forgetProfile(ClearedProfileProjection former) {
        Stream.of(former.avatarUrl(), former.bannerUrl())
                .filter(url -> url != null && !shown(url))
                .forEach(files::deleteAfterCommit);
    }

    /** Counts a member with the team, or with the others. */
    public void setTeam(long memberId, boolean team) {
        int changed = jdbc.sql("UPDATE users SET team = ? WHERE id = ? AND deleted_at IS NULL")
                .params(team, memberId).update();

        if (changed == 0) {
            throw new UserNotFoundException(memberId);
        }
    }

    private boolean shown(String url) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT FROM users WHERE avatar_url = :url OR banner_url = :url)
                    OR EXISTS (SELECT FROM social_media WHERE url = :url AND post_id IS NOT NULL)
                    OR EXISTS (SELECT FROM quote_print WHERE :url IN (image_url, photo_url, design_photo))
                """).param("url", url).query(Boolean.class).single();
    }

    private String temporaryPassword() {
        return random.ints(TEMPORARY_PASSWORD_LENGTH, 0, PASSWORD_ALPHABET.length())
                .mapToObj(index -> String.valueOf(PASSWORD_ALPHABET.charAt(index)))
                .collect(Collectors.joining());
    }
}
