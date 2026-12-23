package com.novelrealm.module.account.profile;

import java.util.IllformedLocaleException;
import java.util.Locale;
import java.util.regex.Pattern;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.module.account.user.UserEntity;

/**
 * The body of {@code PATCH /api/users/me}, a partial update: an absent field is left as it is, an empty bio clears the
 * bio.
 */
record UpdateProfileRequest(
        @Size(min = UserEntity.PSEUDO_MIN_LENGTH, max = UserEntity.PSEUDO_MAX_LENGTH, message = "{PSEUDO_LENGTH}")
        @Nullable String pseudo,

        @Size(max = 280, message = "{BIO_TOO_LONG}")
        @Nullable String bio,

        @Schema(description = "Member language tag. Omitting it or sending null preserves the current language.",
                maxLength = UpdateProfileRequest.MAX_LANGUAGE_LENGTH, pattern = UpdateProfileRequest.TAG_PATTERN)
        @Nullable String language
) {
    static final int MAX_LANGUAGE_LENGTH = 16;
    static final String TAG_PATTERN = "^[a-zA-Z]{2,3}(-[A-Za-z0-9]{2,8})*$";
    private static final Pattern LANGUAGE_FORMAT = Pattern.compile(TAG_PATTERN);

    UpdateProfileRequest {
        if (pseudo != null) {
            pseudo = UserEntity.normalizePseudo(pseudo);
        }
    }

    @Nullable String validatedLanguage() {
        if (language == null) {
            return null;
        }

        if (language.length() > MAX_LANGUAGE_LENGTH || !LANGUAGE_FORMAT.matcher(language).matches()) {
            throw new InvalidProfileFieldException(AccountErrorKind.LANGUAGE_INVALID);
        }

        try {
            new Locale.Builder().setLanguageTag(language);
            int separator = language.indexOf('-');

            if (separator < 0) {
                return language.toLowerCase(Locale.ROOT);
            }

            return language.substring(0, separator).toLowerCase(Locale.ROOT) + language.substring(separator);
        } catch (IllformedLocaleException malformedTag) {
            throw new InvalidProfileFieldException(AccountErrorKind.LANGUAGE_INVALID);
        }
    }
}
