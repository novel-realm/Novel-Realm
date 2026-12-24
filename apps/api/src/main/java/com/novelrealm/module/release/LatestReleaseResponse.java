package com.novelrealm.module.release;

import org.jspecify.annotations.Nullable;

/**
 * The release of the app this server offers, which the app compares with its own version. Every field is null on a
 * server that runs no release, such as a development stack.
 *
 * @param version        the version, such as 1.3.0
 * @param apkUrl         the APK of that version, attached to its GitHub release
 * @param notesUrl       the page of the release, with its notes
 * @param minimumVersion the oldest version of the app this server still serves: an older app must update, null when
 *                       every version is served
 */
public record LatestReleaseResponse(
        @Nullable String version,
        @Nullable String apkUrl,
        @Nullable String notesUrl,
        @Nullable String minimumVersion) {
}
