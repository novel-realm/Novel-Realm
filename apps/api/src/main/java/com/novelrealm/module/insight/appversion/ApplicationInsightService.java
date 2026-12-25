package com.novelrealm.module.insight.appversion;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.appversion.ApplicationInsightResponse.AppVersionInsightResponse;
import com.novelrealm.module.insight.appversion.ApplicationInsightResponse.AppVersionStatus;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.release.LatestReleaseResponse;
import com.novelrealm.module.release.ReleaseService;

/** Counts the versions of the app, newest first. */
@Service
@Transactional(readOnly = true)
class ApplicationInsightService {

    private static final int ACTIVE_DAYS = 7;
    private static final Comparator<String> NEWEST_FIRST = Comparator
            .comparing((String version) -> ReleaseNumber.of(version).orElse(ReleaseNumber.DEVELOPMENT)).reversed()
            .thenComparing(Comparator.naturalOrder());

    private final JdbcClient jdbc;
    private final ReleaseService releases;

    ApplicationInsightService(JdbcClient jdbc, ReleaseService releases) {
        this.jdbc = jdbc;
        this.releases = releases;
    }

    ApplicationInsightResponse application(InsightGroupType group) {
        LatestReleaseResponse release = releases.latest();
        List<InstalledVersion> installed = installed(group);
        List<AppVersionInsightResponse> versions = installed.stream()
                .filter(phones -> !phones.version().isEmpty())
                .map(phones -> new AppVersionInsightResponse(phones.version(), phones.members(), phones.activeMembers(),
                        phones.notificationsEnabled(), status(phones.version(), release)))
                .sorted(Comparator.comparing(AppVersionInsightResponse::version, NEWEST_FIRST))
                .toList();
        long upToDate = versions.stream().filter(version -> version.status() == AppVersionStatus.LATEST)
                .mapToLong(AppVersionInsightResponse::members).sum();

        return new ApplicationInsightResponse(release.version(), release.minimumVersion(),
                sum(installed, InstalledVersion::members), upToDate,
                sum(installed, InstalledVersion::notificationsEnabled), versions);
    }

    /** The last phone of each member, by version. */
    private List<InstalledVersion> installed(InsightGroupType group) {
        return jdbc.sql("""
                SELECT phone.app_version AS version, count(*) AS members,
                    count(*) FILTER (WHERE (p.last_seen_at AT TIME ZONE 'UTC')::date > :lastInactiveDay) AS active_members,
                    count(*) FILTER (WHERE phone.notifications_enabled) AS notifications_enabled
                FROM insight_presence p
                CROSS JOIN LATERAL (SELECT coalesce(d.app_version, '') AS app_version, d.notifications_enabled
                    FROM push_device d WHERE d.user_id = p.user_id ORDER BY d.last_seen_at DESC, d.id DESC LIMIT 1) phone
                WHERE CAST(:team AS boolean) IS NULL OR p.team = :team
                GROUP BY phone.app_version
                """).param("lastInactiveDay", LocalDate.now(ZoneOffset.UTC).minusDays(ACTIVE_DAYS)).param("team", group.team())
                .query(new SimplePropertyRowMapper<>(InstalledVersion.class)).list();
    }

    private static AppVersionStatus status(String version, LatestReleaseResponse release) {
        if (compare(version, release.minimumVersion()).filter(order -> order < 0).isPresent()) {
            return AppVersionStatus.BLOCKED;
        }

        return compare(version, release.version()).filter(order -> order >= 0).isPresent()
                ? AppVersionStatus.LATEST : AppVersionStatus.ACCEPTED;
    }

    /** Empty without a version to compare with, and for a development build, which the app never asks to update. */
    private static Optional<Integer> compare(String version, @Nullable String other) {
        return ReleaseNumber.of(version).flatMap(number -> ReleaseNumber.of(other).map(number::compareTo));
    }

    private static long sum(List<InstalledVersion> installed, ToLongFunction<InstalledVersion> count) {
        return installed.stream().mapToLong(count).sum();
    }

    /** {@code version} is empty for the phones that never said theirs. */
    private record InstalledVersion(String version, long members, long activeMembers,
            long notificationsEnabled) {}

    /** A version as the app reads it: three numbers, and nothing else is a release. */
    private record ReleaseNumber(int major, int minor, int patch) implements Comparable<ReleaseNumber> {

        /** Older than every release: what a build of a developer says it runs has no number. */
        static final ReleaseNumber DEVELOPMENT = new ReleaseNumber(-1, 0, 0);

        private static final Pattern FORM = Pattern.compile("(\\d{1,9})\\.(\\d{1,9})\\.(\\d{1,9})");

        static Optional<ReleaseNumber> of(@Nullable String version) {
            if (version == null) {
                return Optional.empty();
            }

            Matcher numbers = FORM.matcher(version.strip());

            return numbers.matches()
                    ? Optional.of(new ReleaseNumber(Integer.parseInt(numbers.group(1)),
                            Integer.parseInt(numbers.group(2)), Integer.parseInt(numbers.group(3))))
                    : Optional.empty();
        }

        @Override
        public int compareTo(ReleaseNumber other) {
            return Comparator.comparingInt(ReleaseNumber::major).thenComparingInt(ReleaseNumber::minor)
                    .thenComparingInt(ReleaseNumber::patch).compare(this, other);
        }
    }
}
