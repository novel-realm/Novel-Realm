package com.novelrealm.module.notification.device;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/**
 * A device that registers, or tells again the state of its notifications: at sign-in, when FCM renews its token, and
 * each time the app starts.
 *
 * @param token                 the FCM registration token of the app on the device
 * @param notificationsEnabled  whether Android lets the app show notifications at all
 * @param socialEnabled         the reply channel, shared with mentions on earlier versions
 * @param reactionsEnabled      the channel of the reactions
 * @param appVersion            the version of the app, such as 1.5.0, or dev
 * @param syncDeviceId          the device as the sync names it, so that a change it pushed does not ring it back;
 *                              null from an app without the sync, which keeps the one stored
 * @param directEnabled         whether the direct message channel is on
 * @param disabledKinds         comma-separated disabled channels by event kind, null on earlier versions
 */
record PushDeviceRequest(
        @NotBlank(message = "{PUSH_TOKEN_REQUIRED}")
        @Size(max = MAX_TOKEN_LENGTH, message = "{PUSH_TOKEN_TOO_LONG}")
        String token,

        boolean notificationsEnabled,
        boolean socialEnabled,
        boolean reactionsEnabled,

        @Size(max = MAX_VERSION_LENGTH, message = "{APP_VERSION_TOO_LONG}")
        @Nullable String appVersion,

        @Nullable UUID syncDeviceId,
        @Nullable Boolean directEnabled,
        @Schema(description = "Comma-separated disabled kinds. FOLLOWED_POST covers followed posts and replies. MENTION covers posts and comments.")
        @Size(max = 512) @Nullable String disabledKinds
) {

    PushDeviceRequest(String token, boolean enabled, boolean social, boolean reactions, @Nullable String version,
            @Nullable UUID device) {
        this(token, enabled, social, reactions, version, device, null, null);
    }

    static final int MAX_TOKEN_LENGTH = 512;
    static final int MAX_VERSION_LENGTH = 20;
}
