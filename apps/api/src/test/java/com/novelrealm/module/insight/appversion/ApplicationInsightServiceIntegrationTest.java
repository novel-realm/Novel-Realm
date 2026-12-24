package com.novelrealm.module.insight.appversion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.insight.appversion.ApplicationInsightResponse.AppVersionInsightResponse;
import com.novelrealm.module.insight.appversion.ApplicationInsightResponse.AppVersionStatus;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.release.LatestReleaseResponse;
import com.novelrealm.module.release.ReleaseService;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class ApplicationInsightServiceIntegrationTest {

    private final ReleaseService releases = mock(ReleaseService.class);

    @Autowired private JdbcClient jdbc;

    private ApplicationInsightService service;
    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        service = new ApplicationInsightService(jdbc, releases);
    }

    @Test
    void theVersionsAreComparedAsNumbers() {
        offers("1.10.0", "1.9.0");
        phones("1.9.0", "1.10.0", "1.11.0", "1.8.9", "dev");

        ApplicationInsightResponse application = service.application(InsightGroupType.ALL);

        assertThat(application.versions()).extracting(AppVersionInsightResponse::version)
                .containsExactly("1.11.0", "1.10.0", "1.9.0", "1.8.9", "dev");
        assertThat(application.versions()).extracting(AppVersionInsightResponse::status).containsExactly(
                AppVersionStatus.LATEST, AppVersionStatus.LATEST, AppVersionStatus.ACCEPTED, AppVersionStatus.BLOCKED,
                AppVersionStatus.ACCEPTED);
        assertThat(application.upToDate()).isEqualTo(2);
    }

    @Test
    void aMemberCountsOnceByTheirLastPhoneEvenWithoutAVersion() {
        offers("1.13.0", null);
        long member = rows.member("Reader", 60);
        rows.phone(member, "1.12.0", 9, true);
        rows.phone(member, "1.13.0", 2, false);
        long silent = rows.member("Silent", 60);
        rows.phone(silent, null, 1, true);

        ApplicationInsightResponse application = service.application(InsightGroupType.ALL);

        assertThat(application.phones()).isEqualTo(2);
        assertThat(application.notificationsEnabled()).isEqualTo(1);
        assertThat(application.versions())
                .containsExactly(new AppVersionInsightResponse("1.13.0", 1, 1, 0, AppVersionStatus.LATEST));
    }

    @Test
    void aMemberUnseenForAWeekIsNoLongerActive() {
        offers("1.13.0", null);
        rows.phone(rows.member("Recent", 60), "1.13.0", 6, true);
        rows.phone(rows.member("Absent", 60), "1.13.0", 7, true);

        assertThat(service.application(InsightGroupType.ALL).versions())
                .containsExactly(new AppVersionInsightResponse("1.13.0", 2, 1, 2, AppVersionStatus.LATEST));
    }

    @Test
    void theGroupKeepsThePhonesOfTheTeamOrOfTheOthers() {
        offers("1.13.0", null);
        long friend = rows.member("Friend", 60);
        rows.joinsTeam(friend);
        rows.phone(friend, "1.13.0", 1, true);
        rows.phone(rows.member("Reader", 60), "1.12.0", 1, true);

        assertThat(service.application(InsightGroupType.TEAM).versions())
                .extracting(AppVersionInsightResponse::version).containsExactly("1.13.0");
        assertThat(service.application(InsightGroupType.MEMBERS).versions())
                .extracting(AppVersionInsightResponse::version).containsExactly("1.12.0");
    }

    @Test
    void aServerWithoutAReleaseAcceptsEveryVersion() {
        when(releases.latest()).thenReturn(new LatestReleaseResponse(null, null, null, null));
        phones("1.13.0");

        ApplicationInsightResponse application = service.application(InsightGroupType.ALL);

        assertThat(application.latestVersion()).isNull();
        assertThat(application.upToDate()).isZero();
        assertThat(application.versions()).extracting(AppVersionInsightResponse::status)
                .containsExactly(AppVersionStatus.ACCEPTED);
    }

    private void offers(String version, @Nullable String minimumVersion) {
        when(releases.latest()).thenReturn(new LatestReleaseResponse(version, "apk", "notes", minimumVersion));
    }

    private void phones(String... versions) {
        for (String version : versions) {
            rows.phone(rows.member("Runs " + version, 60), version, 1, true);
        }
    }
}
