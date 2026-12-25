package com.novelrealm.module.insight.novel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import com.novelrealm.module.insight.novel.NovelInsightListResponse.NovelInsightResponse;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class NovelInsightServiceIntegrationTest {

    private static final InsightScopeRequest WEEK = new InsightScopeRequest(7, InsightGroupType.ALL);

    @Autowired private JdbcClient jdbc;
    @Autowired private NovelInsightService insights;

    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
    }

    @Test
    void theMostReadNovelComesFirstAndTheLongestReadOneOnATie() {
        long lantern = rows.novel("Lantern City", "chikari", 3);
        long harbour = rows.novel("Harbour", "chikari", 3);
        long orchard = rows.novel("Orchard", "chikari", 3);
        long reader = rows.member("Reader", 20);
        rows.reads(rows.opens(reader, lantern), 1, 1000);
        rows.reads(rows.opens(reader, harbour), 1, 5000);
        rows.reads(rows.opens(reader, orchard), 1, 100);
        rows.reads(rows.opens(rows.member("Second", 20), orchard), 1, 100);

        assertThat(insights.novels(WEEK, null).novels()).extracting(NovelInsightResponse::novelId)
                .containsSubsequence(orchard, harbour, lantern);
    }

    @Test
    void aNovelTheCatalogueDoesNotHoldIsRankedWithoutAnId() {
        long reading = rows.opensUnknown(rows.member("Reader", 20), "Paper Moon", "novelbin");
        rows.reads(reading, 1, 1000);

        NovelInsightResponse found = titled("Paper Moon", insights.novels(WEEK, null));

        assertThat(found.novelId()).isNull();
        assertThat(found.author()).isEqualTo("Writer");
        assertThat(found.sources()).containsExactly("novelbin");
        assertThat(found.libraryMembers()).isEqualTo(1);
        assertThat(found.duplicated()).isFalse();
    }

    @Test
    void aSourceKeepsWhatWasReadThereAlone() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        rows.reads(rows.opens(rows.member("Reader", 20), novel), 1, 1000);
        rows.reads(rows.opensUnknown(rows.member("Second", 20), "Paper Moon", "novelbin"), 1, 1000);

        NovelInsightListResponse answer = insights.novels(WEEK, "novelbin");

        assertThat(answer.readers()).isEqualTo(1);
        assertThat(answer.novels()).extracting(NovelInsightResponse::title).containsExactly("Paper Moon");
    }

    @Test
    void theReadersOfThePeriodBeforeAreToldOnceTheServerKeptThem() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        long reading = rows.opens(rows.member("Reader", 40), novel);
        rows.reads(reading, 1, 1000);
        rows.reads(reading, 9, 1000);
        rows.reads(rows.opens(rows.member("Second", 40), novel), 9, 1000);

        assertThat(titled("Lantern City", insights.novels(new InsightScopeRequest(90, InsightGroupType.ALL), null))
                .previousReaders()).isNull();

        rows.reads(reading, 20, 1000);

        assertThat(titled("Lantern City", insights.novels(WEEK, null)).previousReaders()).isEqualTo(2);
    }

    @Test
    void whatWasWrittenCountsForThePeriodAndTheGroup() {
        long novel = rows.novel("Lantern City", "chikari", 3);
        long chapter = rows.chapter(novel, 1);
        long reader = rows.member("Reader", 40);
        long friend = rows.member("Friend", 40);
        rows.joinsTeam(friend);
        rows.reads(rows.opens(reader, novel), 1, 1000);
        rows.comments(reader, chapter, "Now", 1);
        rows.annotates(reader, chapter, "COMMENT", 1);
        rows.reviews(reader, novel, 4, "Good", 1);
        rows.comments(reader, chapter, "Long ago", 10);
        rows.annotates(reader, chapter, "REACTION", 1);
        rows.annotates(reader, chapter, "QUOTE", 1);
        rows.comments(friend, chapter, "From the team", 1);

        NovelInsightResponse found = titled("Lantern City",
                insights.novels(new InsightScopeRequest(7, InsightGroupType.MEMBERS), null));

        assertThat(found.comments()).isEqualTo(3);
        assertThat(found.reactions()).isEqualTo(1);
    }

    @Test
    void aGroupThatReadNothingHasNoNovel() {
        rows.reads(rows.opens(rows.member("Reader", 20), rows.novel("Lantern City", "chikari", 3)), 1, 1000);

        NovelInsightListResponse answer = insights.novels(new InsightScopeRequest(7, InsightGroupType.TEAM), null);

        assertThat(answer.readers()).isZero();
        assertThat(answer.novels()).isEmpty();
    }

    @Test
    void twoWorksOfOneTitleAreToldAsDuplicated() {
        long novel = rows.novel("The Lantern’s City", "chikari", 3);
        rows.novel("the lanterns city", "novelbin", 3);
        rows.reads(rows.opens(rows.member("Reader", 20), novel), 1, 1000);

        assertThat(insights.novels(WEEK, null).novels()).filteredOn(found -> found.novelId() != null
                && found.novelId() == novel).extracting(NovelInsightResponse::duplicated).isEqualTo(List.of(true));
    }

    @Test
    void anUnknownNovelIsNotFound() {
        assertThatThrownBy(() -> insights.novel(WEEK, Long.MAX_VALUE)).hasMessageContaining("404");
    }

    private static NovelInsightResponse titled(String title, NovelInsightListResponse answer) {
        return answer.novels().stream().filter(novel -> novel.title().equals(title)).findFirst().orElseThrow();
    }
}
