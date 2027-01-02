package com.novelrealm.module.insight.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.insight.scope.InsightGroupType;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricService;
import com.novelrealm.module.insight.source.SourceInsightListResponse.SourceInsightResponse;

/** The index of the test resources lists chikari, romans with its variant romans-be, and polyglot of every language. */
@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class SourceInsightServiceIntegrationTest {

    private static final InsightScopeRequest WEEK = new InsightScopeRequest(7, InsightGroupType.ALL);

    @Autowired private JdbcClient jdbc;
    @Autowired private MetricService metrics;
    @Autowired private SourceInsightService insights;

    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
    }

    @Test
    void theSourcesOfTheIndexAreRankedByReadersAndAVariantCountsWithItsFamily() {
        long reader = rows.member("Reader", 20);
        rows.reads(rows.opens(reader, rows.novel("Lantern City", "romans", 3)), 1, 1000);
        rows.reads(rows.opens(reader, rows.novel("Harbour", "chikari", 3)), 1, 1000);
        rows.reads(rows.opens(rows.member("Second", 20), rows.novel("Orchard", "romans", 3)), 1, 500);

        SourceInsightListResponse answer = insights.sources(WEEK);

        assertThat(answer.readers()).isEqualTo(2);
        assertThat(answer.sources()).extracting(SourceInsightResponse::source)
                .containsExactly("romans", "chikari", "polyglot");
        assertThat(answer.sources().getFirst().languages()).containsExactly("fr");
        assertThat(answer.sources()).first().extracting(source -> source.readers().total(),
                SourceInsightResponse::readingTimeMs, SourceInsightResponse::novelsRead,
                SourceInsightResponse::libraryNovels).containsExactly(2L, 1500L, 2L, 2L);
    }

    @Test
    void aSourceOfEveryLanguageTellsThoseOfItsNovels() {
        long novel = rows.novel("Lantern City", "polyglot", 3);
        rows.publishes(novel, "polyglot", "fr", 1);

        assertThat(of("polyglot", insights.sources(WEEK)).languages()).containsExactly("en", "fr");
    }

    @Test
    void theCatalogueCountsAWorkOnceAndTheOnesOfTheLastSevenDaysApart() {
        long recent = rows.novel("Lantern City", "polyglot", 3);
        rows.publishes(recent, "polyglot", "fr", 1);
        long old = rows.novel("Harbour", "polyglot", 3);
        jdbc.sql("UPDATE novel_editions SET created_at = now() - INTERVAL '8 days' WHERE novel_id = ?").param(old).update();

        SourceInsightResponse polyglot = of("polyglot", insights.sources(WEEK));

        assertThat(polyglot.catalogueNovels()).isEqualTo(2);
        assertThat(polyglot.addedLastWeek()).isEqualTo(1);
        assertThat(polyglot.lastAddedAt()).isNotNull();
    }

    @Test
    void aSourceNobodyReadIsListedAtZero() {
        assertThat(insights.sources(new InsightScopeRequest(7, InsightGroupType.TEAM)).sources())
                .extracting(SourceInsightResponse::source, source -> source.readers().total(),
                        SourceInsightResponse::libraryNovels)
                .contains(tuple("polyglot", 0L, 0L), tuple("romans", 0L, 0L));
    }

    @Test
    void theSourcesTheDatabaseKnowsStandForAnIndexNeverRead() {
        rows.novel("Lantern City", "gone", 3);
        rows.reads(rows.opensUnknown(rows.member("Reader", 20), "Paper Moon", "unlisted"), 1, 1000);
        var withoutIndex = new SourceInsightService(jdbc, metrics, mock(ExtensionIndexService.class));

        SourceInsightListResponse answer = withoutIndex.sources(WEEK);

        assertThat(answer.sources()).extracting(SourceInsightResponse::source).contains("gone", "unlisted");
        assertThat(of("gone", answer).languages()).containsExactly("en");
    }

    @Test
    void aSourceOfARepositoryIsListedUnderItsFixedNameNextToThoseOfTheIndex() {
        rows.novel("Lantern City", "lnreader:royalroad", 3);
        rows.reads(rows.opensUnknown(rows.member("Reader", 20), "Paper Moon", "keiyoushi:komga-home"), 1, 1000);
        rows.opensUnknown(rows.member("Second", 20), "Orchard", "unlisted");

        SourceInsightListResponse answer = insights.sources(WEEK);

        assertThat(answer.sources()).extracting(SourceInsightResponse::source).containsExactly("keiyoushi:komga-home",
                "lnreader:royalroad", "chikari", "polyglot", "romans");
        assertThat(of("keiyoushi:komga-home", answer)).extracting(source -> source.readers().total(),
                SourceInsightResponse::libraryNovels, SourceInsightResponse::catalogueNovels).containsExactly(1L, 1L, 0L);
        assertThat(of("lnreader:royalroad", answer)).extracting(SourceInsightResponse::catalogueNovels,
                SourceInsightResponse::languages).containsExactly(1L, List.of("en"));
    }

    private static SourceInsightResponse of(String key, SourceInsightListResponse answer) {
        return answer.sources().stream().filter(source -> source.source().equals(key)).findFirst().orElseThrow();
    }
}
