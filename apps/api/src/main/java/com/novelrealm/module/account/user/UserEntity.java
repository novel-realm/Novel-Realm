package com.novelrealm.module.account.user;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;
import org.jspecify.annotations.Nullable;

@Entity
@DynamicUpdate
@Table(name = "users")
public class UserEntity {

    public static final int PSEUDO_MIN_LENGTH = 3;
    public static final int PSEUDO_MAX_LENGTH = 30;

    /** Every space, and the letters drawn as an empty one: the Hangul fillers and the empty Braille cell. */
    private static final Pattern BLANK = Pattern.compile("[\\s\\p{Z}\\u115F\\u1160\\u3164\\uFFA0\\u2800]");

    /** Control characters, and the hyphens, direction marks and joiners of words that no script draws. */
    private static final Pattern NEVER_SHOWN = Pattern.compile(
            "[\\p{Cc}\\u00AD\\u034F\\u061C\\u180E\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF]");

    /**
     * A joiner, a variation selector or a tag with nothing to change: after a letter of an alphabet without any, or, for
     * a joiner, before a space or the end. An emoji, a keycap and the scripts drawn with joiners keep theirs.
     */
    private static final Pattern IDLE_JOINER = Pattern.compile(
            "(?<=^|[\\p{ASCII}\\p{IsLatin}\\p{IsGreek}\\p{IsCyrillic}])"
                    + "[\\u200C\\u200D\\uFE00-\\uFE0F\\x{E0020}-\\x{E007F}\\x{E0100}-\\x{E01EF}]+(?!\\u20E3)"
                    + "|[\\u200C\\u200D]+(?= |$)");

    private static final Pattern SPACES = Pattern.compile(" {2,}");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(nullable = false)
    private String pseudo;

    @Column(unique = true)
    private @Nullable String email;

    private @Nullable Instant deletedAt;

    private @Nullable String password;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    // The tokens issued before this moment are refused (platform.security.SessionValidityPort).
    @Column(nullable = false)
    private Instant sessionsValidFrom;

    @Enumerated(EnumType.STRING)
    private @Nullable AuthProviderType provider;

    private @Nullable String bio;

    // A local path under /uploads/avatars/, or the external URL of the Google picture.
    private @Nullable String avatarUrl;

    private @Nullable String bannerUrl;

    @Column(length = 16)
    private @Nullable String language;

    protected UserEntity() {}

    /** The times are those of the creation until {@link #onCreate()} sets those of the insert. */
    public UserEntity(String pseudo, String email, @Nullable String password, AuthProviderType provider) {
        Instant now = Instant.now();
        this.pseudo = pseudo;
        this.email = normalizeEmail(email);
        this.password = password;
        this.provider = provider;
        this.createdAt = now;
        this.updatedAt = now;
        this.sessionsValidFrom = now;
    }

    /**
     * The form an email is stored and compared in: one account per address, whatever case it is typed in. Accounts
     * created before this rule may hold another case, which is why {@link UserRepository} compares in lowercase.
     */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * The one text of a pseudo: the requests clean it on arrival, so its length, its check and its row all agree. What
     * shows nothing is dropped and every space is a plain one, so that no two pseudos differ only by that.
     */
    public static String normalizePseudo(String pseudo) {
        String spaced = BLANK.matcher(pseudo).replaceAll(" ");
        String shown = NEVER_SHOWN.matcher(spaced).replaceAll("");
        String joined = IDLE_JOINER.matcher(shown).replaceAll("");

        return SPACES.matcher(joined).replaceAll(" ").strip();
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        this.sessionsValidFrom = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** The id the database gave the user: reading it before the user is saved is a bug. */
    public Long getId() {
        return Objects.requireNonNull(id, "The user is not saved yet");
    }

    public String getPseudo() {
        return pseudo;
    }

    public void setPseudo(String pseudo) {
        this.pseudo = pseudo;
    }

    public String getEmail() {
        return Objects.requireNonNull(email, "A deleted author has no email");
    }

    public @Nullable String getPassword() {
        return password;
    }

    /** Signs every device out too: the tokens issued until now are refused from their next request on. */
    public void replacePassword(String password) {
        this.password = password;
        this.sessionsValidFrom = Instant.now();
    }

    public Instant getSessionsValidFrom() {
        return sessionsValidFrom;
    }

    public AuthProviderType getProvider() {
        return Objects.requireNonNull(provider, "A deleted author has no sign-in provider");
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** Retain the author key and a safe label for clients that predate the deleted flag. */
    public void deleteAccount() {
        deletedAt = Instant.now();
        sessionsValidFrom = deletedAt;
        pseudo = "Deleted account";
        email = null;
        password = null;
        provider = null;
        bio = null;
        avatarUrl = null;
        bannerUrl = null;
        language = null;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public @Nullable String getBio() {
        return bio;
    }

    public void setBio(@Nullable String bio) {
        this.bio = bio;
    }

    public @Nullable String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(@Nullable String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public @Nullable String getBannerUrl() {
        return bannerUrl;
    }

    public void setBannerUrl(@Nullable String bannerUrl) {
        this.bannerUrl = bannerUrl;
    }

    public @Nullable String getLanguage() {
        return language;
    }

    public void setLanguage(@Nullable String language) {
        this.language = language;
    }

}
