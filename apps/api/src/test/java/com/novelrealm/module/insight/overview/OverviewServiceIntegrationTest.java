package com.novelrealm.module.insight.overview;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.stream.IntStream;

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
import com.novelrealm.module.insight.overview.OverviewResponse.LanguageInsightResponse;
import com.novelrealm.module.insight.overview.OverviewResponse.NewMemberResponse;
import com.novelrealm.module.insight.overview.OverviewResponse.OverviewTodoResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricKind;
import com.novelrealm.module.insight.scope.MetricResponse;

/** The members of these tests are the team, which no other test fills. */
@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class OverviewServiceIntegrationTest {

    private static final InsightScopeRequest TEAM = new InsightScopeRequest(28, InsightGroupType.TEAM);

    @Autowired private JdbcClient jdbc;
    @Autowired private OverviewService overviews;

    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
    }

    @Test
    void aGroupWithoutAnyoneHasItsFiguresAtZero() {
        OverviewResponse overview = overviews.overview(TEAM);

        assertThat(overview.metrics()).extracting(MetricResponse::kind).containsExactly(MetricKind.READERS,
                MetricKind.READING_TIME, MetricKind.FINISHED_CHAPTERS, MetricKind.NOVELS_READ, MetricKind.NEW_MEMBERS,
                MetricKind.MESSAGES);
        assertThat(overview.metrics()).extracting(MetricResponse::total).containsOnly(0L);
        assertThat(overview.todo().unopenedMembers()).isZero();
        assertThat(overview.newestMembers()).isEmpty();
        assertThat(overview.languages()).isEmpty();
    }

    @Test
    void theReportsOfOneTargetAreOneCaseUntilTheyAreReviewedOrExpire() {
        long author = rows.member("Author", 20);
        OverviewTodoResponse before = overviews.overview(TEAM).todo();
        reports("One", author, "MEMBER", author, null);
        reports("Two", author, "MEMBER", author, null);
        reports("Three", author, "REVIEW", author, null);
        reports("Four", author, "CONVERSATION", author, "reviewed_at");
        reports("Five", author, "MESSAGE", author, "expired_at");

        assertThat(overviews.overview(TEAM).todo().reports()).isEqualTo(before.reports() + 2);
    }

    @Test
    void theSheetsOfOneTitleAreOneDuplicatedNovel() {
        long before = overviews.overview(TEAM).todo().duplicatedNovels();
        rows.novel("The Lantern's City", "chikari", 1);
        rows.novel("the lantern’s city", "romans", 1);
        rows.novel("The Lanterns City", "other", 1);

        assertThat(overviews.overview(TEAM).todo().duplicatedNovels()).isEqualTo(before + 1);
    }

    @Test
    void theNewestMembersComeWithTheFirstNovelTheyReadSinceTheyJoined() {
        long lantern = rows.novel("Lantern City", "chikari", 3);
        long harbour = rows.novel("Harbour Song", "romans", 3);
        long reader = teammate("Reader", 9);
        long firstRead = rows.opens(reader, harbour);
        long readLater = rows.opens(reader, lantern);
        rows.finishes(readLater, 1, 12);
        rows.reads(firstRead, 8, 1_000);
        rows.finishes(readLater, 2, 3);
        long hidden = teammate("Hidden", 6);
        rows.reads(rows.opens(hidden, lantern), 5, 500);
        jdbc.sql("INSERT INTO social_preference (user_id, private_profile) VALUES (?, true)").param(hidden).update();
        teammate("Silent", 4);

        OverviewResponse overview = overviews.overview(TEAM);

        assertThat(overview.newestMembers()).usingRecursiveFieldByFieldElementComparatorIgnoringFields("id", "joinedAt")
                .containsExactly(new NewMemberResponse(0, "Silent", Instant.EPOCH, null, null, 0, 0),
                        new NewMemberResponse(0, "Hidden", Instant.EPOCH, null, "chikari", 0, 500),
                        new NewMemberResponse(0, "Reader", Instant.EPOCH, "Harbour Song", "romans", 1, 1_000));
        assertThat(overview.todo().unopenedMembers()).isOne();
    }

    @Test
    void onlyTheLastOnesToJoinInThePeriodAreListed() {
        IntStream.rangeClosed(1, 8).forEach(day -> teammate("Joined" + day, day));
        teammate("Before", 40);

        assertThat(overviews.overview(TEAM).newestMembers()).extracting(NewMemberResponse::pseudo)
                .containsExactly("Joined1", "Joined2", "Joined3", "Joined4", "Joined5", "Joined6");
    }

    @Test
    void theMembersSeenInThePeriodAreCountedByLanguage() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        long french = teammate("French", 5);
        speaks(french, "fr");
        long reading = rows.opens(french, novel);
        rows.reads(reading, 2, 1_000);
        rows.finishes(reading, 1, 2);
        rows.comments(french, rows.chapter(novel, 1), "Again!", 1);
        long returning = teammate("Returning", 60);
        speaks(returning, "fr");
        rows.reads(rows.opens(returning, novel), 50, 9_000);
        rows.comments(returning, rows.chapter(novel, 1), "Back.", 3);
        teammate("Unknown", 5);
        speaks(teammate("Gone", 60), "en");

        assertThat(overviews.overview(TEAM).languages()).containsExactly(
                new LanguageInsightResponse("fr", 2, 1, 1, 1_000, 1, 2),
                new LanguageInsightResponse(null, 1, 1, 0, 0, 0, 0));
    }

    private long teammate(String pseudo, int joinedDaysAgo) {
        long member = rows.member(pseudo, joinedDaysAgo);
        rows.joinsTeam(member);

        return member;
    }

    private void speaks(long member, String language) {
        jdbc.sql("UPDATE users SET language = ? WHERE id = ?").params(language, member).update();
    }

    /** A report by a new reader, closed by the column {@code closedBy} when it is given. */
    private void reports(String reader, long author, String kind, long target, @Nullable String closedBy) {
        long report = jdbc.sql("""
                INSERT INTO social_report (reporter_id, member_id, kind, target_id, reason_code)
                VALUES (?, ?, ?, ?, 'SPAM') RETURNING id
                """).params(rows.member(reader, 1), author, kind, target).query(Long.class).single();

        if (closedBy != null) {
            jdbc.sql("UPDATE social_report SET " + closedBy + " = now() WHERE id = ?").param(report).update();
        }
    }
}
