package com.novelrealm.module.messaging.settings;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.messaging.settings.MessagingSettingsRequest.AudienceChoice;

/** {@code defaultAudience} is who may write when the member chose nobody in particular: their followers on a private profile. */
public record MessagingSettingsResponse(@Nullable AudienceChoice whoCanWrite, EffectiveAudience effectiveAudience,
        EffectiveAudience defaultAudience, boolean readReceipts, boolean pushPreviews) {

    public enum EffectiveAudience { EVERYONE, FOLLOWING, FOLLOWERS, NOBODY }
}
