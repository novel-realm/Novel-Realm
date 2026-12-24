package com.novelrealm.module.insight.scope;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class MetricServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MetricService metrics;

    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
    }

    @Test
    void aReaderOfSeveralDaysCountsOnceInThePeriod() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        long reading = rows.opens(rows.member("Reader", 20), novel);
        rows.reads(reading, 0, 1000);
        rows.reads(reading, 2, 3000);

        MetricResponse readers = one(MetricFilterRequest.ofNovel(novel), InsightGroupType.ALL, MetricKind.READERS);

        assertThat(readers.total()).isEqualTo(1);
        assertThat(readers.daily()).containsExactly(0L, 0L, 0L, 0L, 1L, 0L, 1L);
    }

    @Test
    void thePeriodBeforeIsComparedDayByDayOnceItWasTracked() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        long reading = rows.opens(rows.member("Reader", 20), novel);
        rows.reads(reading, 1, 1000);
        rows.reads(reading, 8, 500);
        rows.reads(reading, 15, 70);

        MetricResponse time = one(MetricFilterRequest.ofNovel(novel), InsightGroupType.ALL, MetricKind.READING_TIME);

        assertThat(time.total()).isEqualTo(1000);
        assertThat(time.previousTotal()).isEqualTo(500);
        assertThat(time.previousDaily()).containsExactly(0L, 0L, 0L, 0L, 0L, 500L, 0L);
    }

    @Test
    void nothingIsComparedWithDaysTheServerDidNotKeep() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        rows.reads(rows.opens(rows.member("Reader", 9), novel), 9, 1000);

        MetricResponse time = one(MetricFilterRequest.ofNovel(novel), InsightGroupType.ALL, MetricKind.READING_TIME);

        assertThat(time.previousTotal()).isNull();
        assertThat(time.previousDaily()).isEmpty();
    }

    @Test
    void anImportedHistoryIsOlderThanTheMemberAndCountsNowhere() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        long reading = rows.opens(rows.member("Reader", 2), novel);
        rows.finishes(reading, 1, 5);
        rows.finishes(reading, 2, 1);

        assertThat(one(MetricFilterRequest.ofNovel(novel), InsightGroupType.ALL, MetricKind.FINISHED_CHAPTERS).total())
                .isEqualTo(1);
    }

    @Test
    void theTeamIsCountedApart() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        long friend = rows.member("Friend", 20);
        rows.joinsTeam(friend);
        rows.reads(rows.opens(friend, novel), 1, 700);
        rows.reads(rows.opens(rows.member("Reader", 20), novel), 1, 300);
        var filter = MetricFilterRequest.ofNovel(novel);

        assertThat(one(filter, InsightGroupType.ALL, MetricKind.READING_TIME).total()).isEqualTo(1000);
        assertThat(one(filter, InsightGroupType.MEMBERS, MetricKind.READING_TIME).total()).isEqualTo(300);
        assertThat(one(filter, InsightGroupType.TEAM, MetricKind.READING_TIME).total()).isEqualTo(700);
    }

    @Test
    void everyKindAnswersForAMemberWithoutAnything() {
        long member = rows.member("Newcomer", 0);
        var scope = new InsightScopeRequest(28, InsightGroupType.ALL);

        List<MetricResponse> all = metrics.metrics(scope, MetricFilterRequest.ofMember(member), List.of(MetricKind.values()));

        assertThat(all).extracting(MetricResponse::kind).containsExactly(MetricKind.values());
        assertThat(all).allSatisfy(metric -> assertThat(metric.daily()).hasSize(28));
        assertThat(all).filteredOn(metric -> metric.total() > 0).extracting(MetricResponse::kind)
                .containsExactly(MetricKind.NEW_MEMBERS);
    }

    private MetricResponse one(MetricFilterRequest filter, InsightGroupType group, MetricKind kind) {
        return metrics.metrics(new InsightScopeRequest(7, group), filter, List.of(kind)).getFirst();
    }
}
