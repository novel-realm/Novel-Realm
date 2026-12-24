package com.novelrealm.module.insight.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.account.supervision.SuspensionResponse;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.insight.member.MemberInsightDetailResponse.MemberNovelInsightResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricKind;
import com.novelrealm.module.insight.scope.MetricResponse;
import com.novelrealm.module.insight.scope.MetricService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class MemberInsightServiceIntegrationTest {

    private static final InsightScopeRequest WEEK = new InsightScopeRequest(7, InsightGroupType.ALL);

    private final MemberSuspensionService suspensions = mock(MemberSuspensionService.class);

    @Autowired private JdbcClient jdbc;
    @Autowired private MemberInsightRepository repository;
    @Autowired private MetricService metrics;

    private MemberInsightService service;
    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        service = new MemberInsightService(repository, metrics, suspensions);
    }

    @Test
    void theMemberSeenLastComesFirst() {
        long paused = rows.member("Paused", 40);
        long today = rows.member("Today", 40);
        long yesterday = rows.member("Yesterday", 40);
        rows.phone(paused, "1.13.0", 10, true);
        rows.phone(today, "1.13.0", 0, true);
        rows.phone(yesterday, "1.13.0", 1, true);

        assertThat(service.members(WEEK, null).members()).extracting(MemberInsightResponse::id)
                .containsSubsequence(today, yesterday, paused);
    }

    @Test
    void aStatusFollowsTheDaysSinceTheMemberJoinedAndWasSeen() {
        long newcomer = rows.member("Newcomer", 6);
        long active = seen(rows.member("Active", 7), 6);
        long paused = seen(rows.member("Paused", 40), 7);
        long lastDayPaused = seen(rows.member("Fading", 40), 20);
        long gone = seen(rows.member("Gone", 40), 21);

        assertThat(List.of(status(newcomer), status(active), status(paused), status(lastDayPaused), status(gone)))
                .containsExactly(MemberActivityStatus.NEW, MemberActivityStatus.ACTIVE, MemberActivityStatus.PAUSED,
                        MemberActivityStatus.PAUSED, MemberActivityStatus.GONE);
    }

    @Test
    void onlyASuspensionInForceShowsBeforeTheRest() {
        long suspended = rows.member("Suspended", 1);
        long served = rows.member("Served", 1);
        long pardoned = rows.member("Pardoned", 1);
        suspends(suspended, null, null);
        suspends(served, Instant.now().minusSeconds(60), null);
        suspends(pardoned, null, Instant.now().minusSeconds(60));

        assertThat(status(suspended)).isEqualTo(MemberActivityStatus.SUSPENDED);
        assertThat(status(served)).isEqualTo(MemberActivityStatus.NEW);
        assertThat(status(pardoned)).isEqualTo(MemberActivityStatus.NEW);
    }

    @Test
    void theReadingIsThatOfThePeriodBesideTheLastFourWeeks() {
        long member = rows.member("Reader", 60);
        long reading = rows.opens(member, rows.novel("Lantern City", "chikari", 9));
        rows.reads(reading, 0, 1_000);
        rows.finishes(reading, 1, 2);
        rows.reads(reading, 27, 5_000);
        rows.reads(reading, 28, 9_000);

        MemberInsightResponse shown = row(WEEK, member);

        assertThat(shown.readingTimeMs()).isEqualTo(1_000);
        assertThat(shown.readingDays()).isEqualTo(2);
        assertThat(shown.finishedChapters()).isEqualTo(1);
        assertThat(shown.recentDays()).hasSize(28).startsWith(5_000L, 0L).endsWith(0L, 1_000L);
    }

    @Test
    void theGroupKeepsTheTeamOrTheOthers() {
        long friend = rows.member("Friend", 10);
        long reader = rows.member("Reader", 10);
        rows.joinsTeam(friend);

        assertThat(ids(InsightGroupType.TEAM, null)).contains(friend).doesNotContain(reader);
        assertThat(ids(InsightGroupType.MEMBERS, null)).contains(reader).doesNotContain(friend);
        assertThat(ids(InsightGroupType.ALL, null)).contains(reader, friend);
    }

    @Test
    void aSourceKeepsThoseWhoReadFromItInThePeriod() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        long reader = rows.member("Reader", 40);
        long former = rows.member("Former", 40);
        long keeper = rows.member("Keeper", 40);
        rows.reads(rows.opens(reader, novel), 1, 1_000);
        rows.reads(rows.opens(former, novel), 9, 1_000);
        rows.opens(keeper, novel);

        assertThat(ids(InsightGroupType.ALL, "chikari")).contains(reader).doesNotContain(former, keeper);
    }

    @Test
    void aPrivateProfileHidesItsNovelsAndNothingElse() {
        long member = rows.member("Discreet", 20);
        long reading = rows.opens(member, rows.novel("Lantern City", "chikari", 5));
        rows.finishes(reading, 2, 1);
        rows.hidesProfile(member);

        MemberInsightResponse listed = row(WEEK, member);
        MemberNovelInsightResponse novel = detail(member).novels().getFirst();

        assertThat(listed.privateProfile()).isTrue();
        assertThat(listed.lastNovelTitle()).isNull();
        assertThat(listed.lastSource()).isEqualTo("chikari");
        assertThat(novel.title()).isNull();
        assertThat(novel.novelId()).isNull();
        assertThat(novel).extracting(MemberNovelInsightResponse::source, MemberNovelInsightResponse::chapter,
                MemberNovelInsightResponse::chapters, MemberNovelInsightResponse::kept).containsExactly("chikari", 2L, 5L, true);
    }

    @Test
    void anImportedNovelNeverOpenedHereHasNoLastReading() {
        long member = rows.member("Importer", 3);
        long imported = rows.opens(member, rows.novel("Old Saga", "novelbin", 9));
        rows.finishes(imported, 7, 5);

        MemberInsightDetailResponse detail = detail(member);

        assertThat(detail.member().opened()).isFalse();
        assertThat(detail.member().lastNovelTitle()).isNull();
        assertThat(detail.sources()).isEmpty();
        assertThat(detail.novels()).singleElement().satisfies(novel -> {
            assertThat(novel.lastReadAt()).isNull();
            assertThat(novel.chapter()).isEqualTo(7);
            assertThat(novel.readingDays()).isZero();
        });
    }

    @Test
    void theNovelsComeLastReadFirstWithWhatAClearedHistoryLeft() {
        long member = rows.member("Reader", 30);
        rows.reads(rows.opens(member, rows.novel("Lantern City", "chikari", 5)), 4, 2_000);
        rows.finishes(rows.opens(member, rows.novel("Night Harbour", "royalroad", 5)), 3, 2);
        rows.opens(member, rows.novel("Unread", "novelbin", 5));

        MemberInsightDetailResponse detail = detail(member);

        assertThat(detail.novels()).extracting(MemberNovelInsightResponse::title)
                .containsExactly("Night Harbour", "Lantern City", "Unread");
        assertThat(detail.novels().get(1).lastReadAt())
                .isEqualTo(LocalDate.now(ZoneOffset.UTC).minusDays(4).atStartOfDay().toInstant(ZoneOffset.UTC));
        assertThat(detail.sources()).containsExactly("royalroad", "chikari");
        assertThat(detail.member().lastNovelTitle()).isEqualTo("Night Harbour");
        assertThat(detail.member().lastSource()).isEqualTo("royalroad");
    }

    @Test
    void aNovelTheCatalogueDoesNotHoldKeepsItsOwnTitle() {
        long member = rows.member("Explorer", 30);
        jdbc.sql("""
                INSERT INTO member_novel (user_id, source, address, title, favorite_at, seq)
                VALUES (?, 'wattpad', '/story/1', 'Unknown Tale', now(), 1)
                """).param(member).update();

        assertThat(detail(member).novels()).containsExactly(
                new MemberNovelInsightResponse(null, "Unknown Tale", "wattpad", true, 0, 0, 0, 0, null));
    }

    @Test
    void theLastPhoneSpeaksForTheMember() {
        long member = rows.member("Reader", 30);
        rows.phone(member, "1.13.0", 1, false);
        rows.phone(member, "1.12.0", 9, true);

        MemberInsightDetailResponse detail = detail(member);

        assertThat(detail.member().appVersion()).isEqualTo("1.13.0");
        assertThat(detail.notificationsEnabled()).isFalse();
        assertThat(detail(rows.member("Phoneless", 30)).notificationsEnabled()).isNull();
    }

    @Test
    void theDetailCountsATeamAccountWhateverTheGroup() {
        long member = rows.member("Friend", 60);
        long novel = rows.novel("Lantern City", "chikari", 5);
        rows.joinsTeam(member);
        rows.reads(rows.opens(member, novel), 1, 3_000);
        rows.comments(member, rows.chapter(novel, 1), "First!", 1);
        rows.comments(member, rows.chapter(novel, 1), "Long ago.", 50);
        var suspension = new SuspensionResponse(4, ReportReason.SPAM, Instant.now(), null);
        when(suspensions.current(member)).thenReturn(Optional.of(suspension));

        MemberInsightDetailResponse detail =
                service.member(new InsightScopeRequest(7, InsightGroupType.MEMBERS), member);

        assertThat(detail.metrics()).extracting(MetricResponse::kind).containsExactly(MetricKind.READING_TIME,
                MetricKind.FINISHED_CHAPTERS, MetricKind.READING_DAYS, MetricKind.TIME_PER_READING_DAY, MetricKind.MESSAGES);
        assertThat(detail.metrics()).extracting(MetricResponse::total).containsExactly(3_000L, 0L, 1L, 3_000L, 1L);
        assertThat(detail.team()).isTrue();
        assertThat(detail.passwordAccount()).isTrue();
        assertThat(detail.writtenMessages()).isEqualTo(2);
        assertThat(detail.suspension()).isEqualTo(suspension);
    }

    @Test
    void anUnknownOrDeletedMemberIsNotFound() {
        long deleted = rows.member("Leaver", 30);
        jdbc.sql("""
                UPDATE users SET deleted_at = now(), pseudo = 'Deleted account', email = NULL, provider = NULL, password = NULL
                WHERE id = ?
                """).param(deleted).update();

        assertThat(ids(InsightGroupType.ALL, null)).doesNotContain(deleted);
        assertThatThrownBy(() -> service.member(WEEK, deleted)).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.code()).isEqualTo(Platform.RESOURCE_NOT_FOUND));
        assertThatThrownBy(() -> service.member(WEEK, Long.MAX_VALUE)).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.code()).isEqualTo(Platform.RESOURCE_NOT_FOUND));
    }

    private long seen(long member, int daysAgo) {
        rows.phone(member, "1.13.0", daysAgo, true);

        return member;
    }

    private void suspends(long member, @Nullable Instant end, @Nullable Instant lifted) {
        jdbc.sql("""
                INSERT INTO member_suspension (user_id, reason_code, started_at, ends_at, lifted_at)
                VALUES (:member, 'SPAM', now() - interval '1 day', CAST(:end AS timestamptz), CAST(:lifted AS timestamptz))
                """).param("member", member).param("end", end == null ? null : end.toString())
                .param("lifted", lifted == null ? null : lifted.toString()).update();
    }

    private MemberActivityStatus status(long member) {
        return row(WEEK, member).status();
    }

    private MemberInsightResponse row(InsightScopeRequest scope, long member) {
        return service.members(scope, null).members().stream().filter(shown -> shown.id() == member).findFirst().orElseThrow();
    }

    private List<Long> ids(InsightGroupType group, @Nullable String source) {
        return service.members(new InsightScopeRequest(7, group), source).members().stream()
                .map(MemberInsightResponse::id).toList();
    }

    private MemberInsightDetailResponse detail(long member) {
        return service.member(WEEK, member);
    }
}
