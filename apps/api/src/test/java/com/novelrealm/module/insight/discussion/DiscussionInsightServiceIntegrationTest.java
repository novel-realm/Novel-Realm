package com.novelrealm.module.insight.discussion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.insight.discussion.DiscussionInsightResponse.DiscussedNovelResponse;
import com.novelrealm.module.insight.discussion.DiscussionInsightResponse.WritingMemberResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricKind;
import com.novelrealm.module.insight.scope.MetricResponse;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class DiscussionInsightServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private DiscussionInsightService service;

    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
    }

    @Test
    void aPostAboutANovelCountsForItsAuthorAndNotForTheNovel() {
        long novel = rows.novel("Lantern City", "chikari", 5);
        long member = rows.member("Writer", 60);
        rows.comments(member, rows.chapter(novel, 1), "Nice", 2);
        rows.comments(member, rows.chapter(novel, 2), "Out of the period", 9);
        reviews(member, novel);
        posts(member, novel);

        DiscussionInsightResponse discussions = discussions(InsightGroupType.ALL);

        assertThat(discussions.novels()).filteredOn(discussed -> discussed.novelId() == novel)
                .containsExactly(new DiscussedNovelResponse(novel, "Lantern City", 2, 1, 0, 1, 1));
        assertThat(discussions.members()).filteredOn(writer -> writer.memberId() == member).singleElement()
                .satisfies(writer -> {
                    assertThat(writer).extracting(WritingMemberResponse::messages, WritingMemberResponse::chapterComments,
                            WritingMemberResponse::reviews, WritingMemberResponse::feedMessages).containsExactly(3L, 1L, 1L, 1L);
                    assertThat(writer.lastAt()).isBetween(Instant.now().minusSeconds(600), Instant.now());
                });
    }

    @Test
    void theMostDiscussedNovelAndTheMemberWhoWroteMostComeFirst() {
        long quiet = rows.novel("Quiet Lake", "chikari", 5);
        long busy = rows.novel("Busy Harbour", "chikari", 5);
        long talker = rows.member("Talker", 60);
        long whisperer = rows.member("Whisperer", 60);
        rows.comments(whisperer, rows.chapter(quiet, 1), "Hm", 1);
        rows.comments(talker, rows.chapter(busy, 1), "Ha", 1);
        rows.comments(talker, rows.chapter(busy, 2), "Ho", 1);

        DiscussionInsightResponse discussions = discussions(InsightGroupType.ALL);

        assertThat(discussions.novels()).extracting(DiscussedNovelResponse::novelId).containsSubsequence(busy, quiet);
        assertThat(discussions.members()).extracting(WritingMemberResponse::memberId)
                .containsSubsequence(talker, whisperer);
    }

    @Test
    void theTeamIsCountedApart() {
        long novel = rows.novel("Lantern City", "chikari", 5);
        long friend = rows.member("Friend", 60);
        rows.joinsTeam(friend);
        rows.comments(friend, rows.chapter(novel, 1), "Ours", 1);

        assertThat(discussions(InsightGroupType.TEAM).novels()).extracting(DiscussedNovelResponse::novelId).contains(novel);
        assertThat(discussions(InsightGroupType.MEMBERS).novels()).extracting(DiscussedNovelResponse::novelId)
                .doesNotContain(novel);
        assertThat(discussions(InsightGroupType.MEMBERS).members()).extracting(WritingMemberResponse::memberId)
                .doesNotContain(friend);
    }

    @Test
    void theFiguresComeInTheOrderOfThePage() {
        assertThat(discussions(InsightGroupType.ALL).metrics()).extracting(MetricResponse::kind).containsExactly(
                MetricKind.MESSAGES, MetricKind.WRITERS, MetricKind.PASSAGE_COMMENTS, MetricKind.CHAPTER_COMMENTS,
                MetricKind.REVIEWS, MetricKind.FEED_MESSAGES, MetricKind.REACTIONS, MetricKind.QUOTES);
    }

    private DiscussionInsightResponse discussions(InsightGroupType group) {
        return service.discussions(new InsightScopeRequest(7, group));
    }

    private void reviews(long member, long novel) {
        jdbc.sql("""
                INSERT INTO review (user_id, novel_id, rating, body, created_at, updated_at)
                VALUES (?, ?, 4, 'Lovely', now() AT TIME ZONE 'UTC', now() AT TIME ZONE 'UTC')
                """).params(member, novel).update();
    }

    private void posts(long member, long novel) {
        jdbc.sql("INSERT INTO social_post (author_id, kind, novel_id, body) VALUES (?, 'NOTE', ?, 'Read this')")
                .params(member, novel).update();
    }
}
