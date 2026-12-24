package com.novelrealm.module.insight.novel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.NovelReaderResponse;
import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.NovelReviewResponse;
import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.NovelSheetResponse;
import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.ReadingStepResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class NovelInsightServiceDetailIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private NovelInsightService insights;

    private Rows rows;
    private long novel;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        novel = rows.novel("Lantern City", "chikari", 30);
    }

    @Test
    void aReaderIsToldByTheFurthestChapterTheyFinishedOrOpened() {
        long reading = rows.opens(rows.member("Reader", 40), novel);
        rows.reads(reading, 3, 5000);
        rows.reads(reading, 2, 1000);
        rows.finishes(reading, 3, 3);
        rows.leaves(reading, 12, 2);

        assertThat(detail().readers()).extracting(NovelReaderResponse::pseudo, NovelReaderResponse::source,
                NovelReaderResponse::chapter, NovelReaderResponse::readingTimeMs, NovelReaderResponse::readingDays,
                NovelReaderResponse::kept).containsExactly(tuple("Reader", "chikari", 12L, 6000L, 2L, true));
    }

    @Test
    void aReaderStoppedOnceTheyLeftTheNovelForTwoWeeks() {
        rows.leaves(rows.opens(rows.member("Stopped", 40), novel), 2, 14);
        rows.leaves(rows.opens(rows.member("Still here", 40), novel), 4, 13);
        rows.finishes(rows.opens(rows.member("Ahead", 40), novel), 11, 1);

        assertThat(detail().steps()).extracting(ReadingStepResponse::toChapter, ReadingStepResponse::members,
                ReadingStepResponse::stillReading, ReadingStepResponse::stopped)
                .containsExactly(tuple(5L, 2L, 1L, 1L), tuple(10L, 0L, 0L, 0L), tuple(20L, 1L, 1L, 0L));
    }

    @Test
    void aHistoryImportedFromBeforeTheMemberJoinedOpensNothing() {
        rows.finishes(rows.opens(rows.member("Importer", 5), novel), 20, 9);

        NovelInsightDetailResponse answer = detail();

        assertThat(answer.openedMembers()).isZero();
        assertThat(answer.libraryMembers()).isEqualTo(1);
        assertThat(answer.steps()).isEmpty();
    }

    @Test
    void aPrivateReaderIsCountedAndNeverNamedAsAReader() {
        long discreet = rows.member("Discreet", 40);
        rows.hidesProfile(discreet);
        rows.finishes(rows.opens(discreet, novel), 8, 1);
        rows.reviews(discreet, novel, 5, "Loved it", 1);

        NovelInsightDetailResponse answer = detail();

        assertThat(answer.openedMembers()).isEqualTo(1);
        assertThat(answer.steps()).extracting(ReadingStepResponse::members).containsExactly(0L, 1L);
        assertThat(answer.readers()).isEmpty();
        assertThat(answer.reviews()).extracting(NovelReviewResponse::pseudo, NovelReviewResponse::chapter)
                .containsExactly(tuple("Discreet", null));
    }

    @Test
    void aReviewTellsWhereItsReaderIsAndMayBeARatingAlone() {
        long reader = rows.member("Reader", 40);
        rows.finishes(rows.opens(reader, novel), 8, 1);
        rows.reviews(reader, novel, 4, null, 60);
        rows.reviews(rows.member("Passer-by", 40), novel, 1, "No", 2);

        NovelInsightDetailResponse answer = detail();

        assertThat(answer.rating()).isEqualTo(2.5);
        assertThat(answer.reviews()).extracting(NovelReviewResponse::pseudo, NovelReviewResponse::body,
                NovelReviewResponse::chapter).containsExactly(tuple("Passer-by", "No", null), tuple("Reader", null, 8L));
    }

    @Test
    void theSheetsAreItsEditionsThenThoseOfTheWorksOfItsTitle() {
        rows.publishes(novel, "novelbin", "fr", 40);
        long twin = rows.novel("lantern-city", "royalroad", 5);
        rows.leaves(rows.opens(rows.member("Elsewhere", 40), twin), 1, 1);
        long talker = rows.member("Talker", 40);
        rows.comments(talker, rows.chapter(twin, 2), "Hello", 90);
        rows.reviews(talker, twin, 3, "Fine", 90);

        NovelInsightDetailResponse answer = detail();

        assertThat(answer.chapters()).isEqualTo(40);
        assertThat(answer.sheets()).extracting(NovelSheetResponse::source, NovelSheetResponse::current,
                NovelSheetResponse::readers, NovelSheetResponse::comments, NovelSheetResponse::reviews)
                .containsExactly(tuple("chikari", true, 0L, 0L, 0L), tuple("novelbin", true, 0L, 0L, 0L),
                        tuple("royalroad", false, 1L, 1L, 1L));
    }

    @Test
    void theGroupNarrowsTheMembersOfTheNovel() {
        long friend = rows.member("Friend", 40);
        rows.joinsTeam(friend);
        rows.leaves(rows.opens(friend, novel), 1, 1);
        rows.leaves(rows.opens(rows.member("Reader", 40), novel), 1, 1);

        NovelInsightDetailResponse answer = insights.novel(new InsightScopeRequest(7, InsightGroupType.TEAM), novel);

        assertThat(answer.openedMembers()).isEqualTo(1);
        assertThat(answer.libraryMembers()).isEqualTo(1);
        assertThat(answer.readers()).extracting(NovelReaderResponse::pseudo).containsExactly("Friend");
    }

    @Test
    void aNovelNobodyOpenedAnswersItsFiguresAtZero() {
        NovelInsightDetailResponse answer = detail();

        assertThat(answer.rating()).isNull();
        assertThat(answer.metrics()).hasSize(6).allSatisfy(metric -> assertThat(metric.total()).isZero());
        assertThat(answer.commentedChapters()).isEmpty();
        assertThat(answer.sheets()).hasSize(1);
    }

    private NovelInsightDetailResponse detail() {
        return insights.novel(new InsightScopeRequest(7, InsightGroupType.ALL), novel);
    }
}
