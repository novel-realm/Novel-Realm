package com.novelrealm.module.insight.retention;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.insight.retention.RetentionInsightResponse.RetentionGroupResponse;
import com.novelrealm.module.insight.retention.RetentionInsightResponse.RetentionMarkResponse;
import com.novelrealm.module.insight.retention.RetentionInsightResponse.RetentionWeekResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** The members of these tests are the team, which no other test fills. */
@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class RetentionInsightServiceIntegrationTest {

    private static final InsightScopeRequest WEEK = new InsightScopeRequest(7, InsightGroupType.TEAM);

    @Autowired private JdbcClient jdbc;
    @Autowired private RetentionInsightService retentions;

    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
    }

    @Test
    void aGroupWithoutAnyoneHasNoShare() {
        RetentionInsightResponse retention = retentions.retention(WEEK);

        assertThat(retention.marks()).containsExactly(new RetentionMarkResponse(1, null, 0),
                new RetentionMarkResponse(7, null, 0), new RetentionMarkResponse(30, null, 0));
        assertThat(retention.curve()).isEmpty();
        assertThat(retention.weeks()).isEmpty();
        assertThat(retention.firstNovels()).isEmpty();
        assertThat(retention.languages()).isEmpty();
    }

    @Test
    void aMarkCountsAmongTheMembersWhoJoinedThatLongAgoWhateverThePeriod() {
        joins("Loyal", 20, Duration.ofDays(7));
        joins("Curious", 20, Duration.ofDays(7).minusMinutes(1));
        joins("Newcomer", 3, Duration.ofDays(1));
        joins("JustHere", 0, Duration.ZERO);

        RetentionInsightResponse retention = retentions.retention(WEEK);

        assertThat(retention.marks()).containsExactly(new RetentionMarkResponse(1, 1.0, 3),
                new RetentionMarkResponse(7, 0.5, 2), new RetentionMarkResponse(30, null, 0));
        assertThat(retention.firstSteps().joined()).isEqualTo(2);
        assertThat(retention.unopened()).isEqualTo(2);
    }

    @Test
    void theCurveStopsWhereFewerThanFiveMembersJoinedLongEnoughAgo() {
        IntStream.range(0, 4).forEach(index -> joins("Early" + index, 30, Duration.ofDays(index)));
        joins("Late", 3, Duration.ZERO);

        assertThat(retentions.retention(WEEK).curve()).containsExactly(1.0, 0.6, 0.4, 0.2);
    }

    @Test
    void theCurveGoesNoFurtherThanSixtyDays() {
        IntStream.range(0, 5).forEach(index -> joins("Early" + index, 100, Duration.ofDays(90)));

        assertThat(retentions.retention(WEEK).curve()).isEqualTo(Collections.nCopies(61, 1.0));
    }

    @Test
    void theTwelveLastWeeksWithANewMemberComeNewestFirst() {
        IntStream.range(0, 13).forEach(week -> joins("Week" + week, 7 * week, Duration.ZERO));

        List<RetentionWeekResponse> weeks = retentions.retention(WEEK).weeks();

        assertThat(weeks).hasSize(12).extracting(RetentionWeekResponse::weekStart)
                .isSortedAccordingTo(Comparator.reverseOrder())
                .allMatch(start -> start.getDayOfWeek() == DayOfWeek.MONDAY);
        assertThat(weeks.getFirst().weekStart()).isEqualTo(mondayOf(joinedOn("Week0")));
        assertThat(weeks.getFirst().marks()).extracting(RetentionMarkResponse::day)
                .containsExactly(1, 2, 3, 5, 7, 14, 21, 30);
        assertThat(weeks.getFirst().marks()).extracting(RetentionMarkResponse::share).containsOnlyNulls();
        assertThat(weeks.getLast().marks()).extracting(RetentionMarkResponse::share).containsOnly(0.0);
    }

    @Test
    void theMembersAreGroupedByTheFirstNovelTheyReadSinceTheyJoined() {
        long lantern = rows.novel("Lantern City", "chikari", 3);
        long harbour = rows.novel("Harbour Song", "romans", 3);
        long finisher = joins("Finisher", 20, Duration.ofDays(10));
        long readLater = rows.opens(finisher, harbour);
        rows.finishes(readLater, 1, 25);
        rows.reads(rows.opens(finisher, lantern), 18, 1_000);
        rows.finishes(readLater, 2, 12);
        long opener = joins("Opener", 20, Duration.ZERO);
        rows.reads(rows.opens(opener, lantern), 18, 1_000);
        jdbc.sql("UPDATE member_novel SET favorite_at = NULL WHERE user_id = ?").param(opener).update();
        joins("Silent", 20, Duration.ZERO);

        RetentionInsightResponse retention = retentions.retention(WEEK);

        assertThat(retention.firstNovels()).containsExactly(
                new RetentionGroupResponse("Lantern City", 2, 0.5, 0.5, List.of(new RetentionMarkResponse(1, 0.5, 2),
                        new RetentionMarkResponse(7, 0.5, 2), new RetentionMarkResponse(30, null, 0))),
                new RetentionGroupResponse(null, 1, 0, 0, List.of(new RetentionMarkResponse(1, 0.0, 1),
                        new RetentionMarkResponse(7, 0.0, 1), new RetentionMarkResponse(30, null, 0))));
        assertThat(retention.firstSources()).extracting(RetentionGroupResponse::label).containsExactly("chikari", null);
    }

    @Test
    void theEightFirstNovelsWithTheMostMembersAreListed() {
        IntStream.rangeClosed(1, 9).forEach(index -> {
            long novel = rows.novel("Novel " + index, "chikari", 1);
            IntStream.rangeClosed(1, index == 9 ? 2 : 1).forEach(reader -> rows.reads(
                    rows.opens(joins("Reader" + index + "x" + reader, 5, Duration.ZERO), novel), 1, 1_000));
        });

        assertThat(retentions.retention(WEEK).firstNovels()).extracting(RetentionGroupResponse::label)
                .containsExactly("Novel 9", "Novel 1", "Novel 2", "Novel 3", "Novel 4", "Novel 5", "Novel 6",
                        "Novel 7");
    }

    @Test
    void theMembersWhoseAppNeverSaidItsLanguageComeUnderNoLabel() {
        long french = joins("French", 5, Duration.ZERO);
        jdbc.sql("UPDATE users SET language = 'fr' WHERE id = ?").param(french).update();
        joins("Unknown", 5, Duration.ZERO);

        assertThat(retentions.retention(WEEK).languages()).extracting(RetentionGroupResponse::label)
                .containsExactly("fr", null);
    }

    /** A member of the team who joined that many days and an hour ago, last seen {@code stay} after that. */
    private long joins(String pseudo, int daysAgo, Duration stay) {
        long member = rows.member(pseudo, daysAgo);
        rows.joinsTeam(member);
        jdbc.sql("""
                UPDATE users SET created_at = (now() - make_interval(days => ?, hours => 1)) AT TIME ZONE 'UTC'
                WHERE id = ?
                """).params(daysAgo, member).update();
        jdbc.sql("""
                INSERT INTO sync_device (user_id, device_id, last_batch_id, last_seen_at)
                SELECT id, :device, :device, created_at AT TIME ZONE 'UTC' + make_interval(secs => :stay)
                FROM users WHERE id = :member
                """).param("device", UUID.randomUUID()).param("stay", stay.toSeconds())
                .param("member", member).update();

        return member;
    }

    private LocalDate joinedOn(String pseudo) {
        return jdbc.sql("SELECT created_at::date FROM users WHERE pseudo = ?").param(pseudo).query(LocalDate.class)
                .single();
    }

    private static LocalDate mondayOf(LocalDate day) {
        return day.minusDays(day.getDayOfWeek().getValue() - 1L);
    }
}
