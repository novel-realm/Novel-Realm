package com.novelrealm.module.social.member;

import java.util.List;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.social.member.SocialPreferencesResponse.SpoilerMode;

/**
 * An omitted field keeps its current value. An empty selection clears it, and so does an empty accent, which gives the
 * profile the colours of its banner; {@code none} keeps the app's own colours.
 */
public record SocialPreferencesRequest(
        @Nullable Boolean privateProfile,
        @Nullable Boolean shareLibrary,
        @Nullable List<@NotNull(message = "{SOCIAL_ID_REQUIRED}") @Positive(message = "{SOCIAL_ID_INVALID}") Long> sharedShelfIds,
        @Nullable @Size(max = 3, message = "{TOO_MANY_SHOWCASE_NOVELS}")
        List<@NotNull(message = "{SOCIAL_ID_REQUIRED}") @Positive(message = "{SOCIAL_ID_INVALID}") Long> showcaseNovelIds,
        @Nullable Boolean showComments,
        @Nullable Boolean showStats,
        @Nullable @Pattern(regexp = "|none|crimson|ember|amber|emerald|azure|violet", message = "{UNKNOWN_ACCENT}") String accent,
        @Nullable SpoilerMode spoilers) {

    /** Whether others would read more of the profile than they do, or read it otherwise. Hiding a part shows nothing. */
    boolean showsMoreThan(SocialPreferencesResponse current) {
        return Boolean.FALSE.equals(privateProfile) && current.privateProfile()
                || Boolean.TRUE.equals(shareLibrary) && !current.shareLibrary()
                || Boolean.TRUE.equals(showComments) && !current.showComments()
                || Boolean.TRUE.equals(showStats) && !current.showStats()
                || sharedShelfIds != null && !current.sharedShelfIds().containsAll(sharedShelfIds)
                || showcaseNovelIds != null && !current.showcaseNovelIds().containsAll(showcaseNovelIds)
                || accent != null && !accent.isEmpty() && !accent.equals(current.accent());
    }
}
