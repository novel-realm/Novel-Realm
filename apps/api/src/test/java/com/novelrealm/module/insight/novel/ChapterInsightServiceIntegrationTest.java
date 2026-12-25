package com.novelrealm.module.insight.novel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.time.Duration;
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
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class ChapterInsightServiceIntegrationTest {

    private static final InsightScopeRequest WEEK = new InsightScopeRequest(7, InsightGroupType.ALL);

    @Autowired private JdbcClient jdbc;
    @Autowired private ChapterInsightService insights;

    private Rows rows;
    private long novel;
    private long reader;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        novel = rows.novel("Lantern City", "chikari", 5);
        reader = rows.member("Reader", 40);
    }

    @Test
    void theMostCommentedChapterComesFirstWhateverItsReactions() {
        rows.annotates(reader, rows.chapter(novel, 1), "REACTION", 1);
        rows.annotates(reader, rows.chapter(novel, 1), "QUOTE", 1);
        rows.comments(reader, rows.chapter(novel, 2), "One", 1);
        rows.annotates(rows.member("Second", 40), rows.chapter(novel, 2), "COMMENT", 1);
        rows.comments(reader, rows.chapter(novel, 3), "Alone", 1);

        assertThat(insights.chapters(WEEK, novel)).extracting(ChapterInsightResponse::chapter,
                ChapterInsightResponse::passageComments, ChapterInsightResponse::chapterComments,
                ChapterInsightResponse::reactions, ChapterInsightResponse::quotes, ChapterInsightResponse::members)
                .containsExactly(tuple(2L, 1L, 1L, 0L, 0L, 2L), tuple(3L, 0L, 1L, 0L, 0L, 1L),
                        tuple(1L, 0L, 0L, 1L, 1L, 1L));
    }

    @Test
    void theLastTimeIsTheOneOfItsLatestMarkInUtc() {
        rows.comments(reader, rows.chapter(novel, 1), "Now", 0);

        assertThat(insights.chapters(WEEK, novel).getFirst().lastAt())
                .isBetween(Instant.now().minus(Duration.ofMinutes(5)), Instant.now().plus(Duration.ofMinutes(5)));
    }

    @Test
    void anOlderCommentAndAnotherGroupAreLeftOut() {
        rows.comments(reader, rows.chapter(novel, 1), "Old", 7);
        rows.comments(reader, rows.chapter(novel, 2), "Recent", 6);

        assertThat(insights.chapters(WEEK, null)).filteredOn(chapter -> chapter.novelId() == novel)
                .extracting(ChapterInsightResponse::chapter).containsExactly(2L);
        assertThat(insights.chapters(new InsightScopeRequest(7, InsightGroupType.TEAM), novel)).isEmpty();
    }
}
