package com.novelrealm.module.insight.appversion;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * The phones the server knows of, one per member: their last seen.
 *
 * @param latestVersion  the version the server offers, null on a server that runs no release
 * @param minimumVersion the oldest one it still serves, null when it serves them all
 */
record ApplicationInsightResponse(@Nullable String latestVersion, @Nullable String minimumVersion, long phones,
        long upToDate, long notificationsEnabled, List<AppVersionInsightResponse> versions) {

    enum AppVersionStatus { LATEST, ACCEPTED, BLOCKED }

    /** {@code activeMembers} were seen in the last 7 days. */
    record AppVersionInsightResponse(String version, long members, long activeMembers, long notificationsEnabled,
            AppVersionStatus status) {}
}
