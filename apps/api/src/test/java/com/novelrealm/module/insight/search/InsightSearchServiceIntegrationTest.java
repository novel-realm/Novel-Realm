package com.novelrealm.module.insight.search;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.novelrealm.module.insight.search.InsightSearchResponse.FoundMemberResponse;
import com.novelrealm.module.insight.search.InsightSearchResponse.FoundNovelResponse;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class InsightSearchServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private InsightSearchService search;

    private Rows rows;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
    }

    @Test
    void theNamesThatStartWithTheWordsComeBeforeThoseThatHoldThem() {
        rows.member("Azquorra", 1);
        rows.member("Quorra", 1);

        assertThat(search.search(" quor ").members()).extracting(FoundMemberResponse::pseudo)
                .containsExactly("Quorra", "Azquorra");
    }

    @Test
    void theCaseAndTheAccentsAreIgnoredOnBothSides() {
        rows.novel("L’Été des Zéphyrs", "chikari", 1);

        assertThat(search.search("ete des zephyrs").novels()).hasSize(1);
        assertThat(search.search("ÉTÉ DES ZÉPHYRS").novels()).hasSize(1);
    }

    @Test
    void aNovelIsFoundByItsAuthorAndAMemberWhoLeftIsNot() {
        long novel = rows.novel("Lantern City", "chikari", 1);
        jdbc.sql("UPDATE novels SET author = 'Vyxanne Oldcastle' WHERE id = ?").param(novel).update();
        long left = rows.member("Vyxanne", 1);
        jdbc.sql("""
                UPDATE users SET deleted_at = now(), email = NULL, provider = NULL, password = NULL,
                    pseudo = 'Deleted account' WHERE id = ?
                """).param(left).update();

        assertThat(search.search("vyxanne").novels()).extracting(FoundNovelResponse::id).containsExactly(novel);
        assertThat(search.search("deleted account").members()).isEmpty();
    }

    @Test
    void theWildcardsOfSqlArePlainCharacters() {
        rows.member("Half_Moon", 1);
        rows.member("HalfXMoon", 1);
        rows.novel("100% Lantern", "chikari", 1);

        assertThat(search.search("half_moon").members()).extracting(FoundMemberResponse::pseudo)
                .containsExactly("Half_Moon");
        assertThat(search.search("0%").novels()).extracting(FoundNovelResponse::title).containsExactly("100% Lantern");
        assertThat(search.search("%%").members()).isEmpty();
    }

    @Test
    void onlyTheFirstFiveAreGivenAndOneCharacterFindsNothing() {
        IntStream.rangeClosed(1, 6).forEach(number -> rows.member("Zyqqo" + number, 1));

        assertThat(search.search("zyqqo").members()).extracting(FoundMemberResponse::pseudo)
                .containsExactly("Zyqqo1", "Zyqqo2", "Zyqqo3", "Zyqqo4", "Zyqqo5");
        assertThat(search.search(" z ").members()).isEmpty();
        assertThat(search.search("e\u0301").members()).isEmpty();
    }
}
