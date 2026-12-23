package com.novelrealm.module.catalog.edition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.EditionService.SourceAddress;
import com.novelrealm.module.catalog.edition.EditionService.SourcePage;

@DataJpaTest
@Import({PostgresContainerConfiguration.class, EditionService.class})
class EditionServiceTest {

    private static final String SOURCE = "romans";
    private static final SourceAddress SAGA_AT_SOURCE = new SourceAddress(SOURCE, "/roman/saga", "fr");
    private static final Duration INTERVAL = Duration.ofHours(6);

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private EditionService editions;

    private long alice;

    @BeforeEach
    void signIn() {
        alice = EditionRepositoryTest.member(entities, "alice");
    }

    @Test
    void listsTheEditionsOfAWorkTheFirstStoredFirst() {
        long novelId = EditionRepositoryTest.novel(entities, "saga");
        EditionResponse first = editions.create(novelId, SAGA_AT_SOURCE, alice);
        EditionResponse second = editions.create(novelId, new SourceAddress("other", "/saga", "en"), alice);

        assertThat(editions.editionsOf(novelId)).extracting(EditionResponse::id)
                .containsExactly(first.id(), second.id());
        assertThat(editions.defaultEditionOf(novelId)).isEqualTo(first.id());
        assertThat(editions.requireEdition(second.id()).novelId()).isEqualTo(novelId);
        assertThat(editions.editionsByIds(List.of(second.id(), -1L))).containsOnlyKeys(second.id());
        assertThat(editions.editionsOf(-1L)).isEmpty();
    }

    @Test
    void readsAnEditionOrFailsWithItsCode() {
        long novelId = EditionRepositoryTest.novel(entities, "saga");
        EditionResponse stored = editions.create(novelId, SAGA_AT_SOURCE, alice);

        assertThat(editions.requireEdition(stored.id()))
                .isEqualTo(new EditionResponse(stored.id(), novelId, SOURCE, "/roman/saga", "fr"));
        assertThatThrownBy(() -> editions.requireEdition(-1L))
                .isInstanceOf(EditionNotFoundException.class)
                .extracting(exception -> ((EditionNotFoundException) exception).code().name())
                .isEqualTo("EDITION_NOT_FOUND");
    }

    @Test
    void aWorkWithoutAnEditionHasNoneToGive() {
        long novelId = EditionRepositoryTest.novel(entities, "saga");

        assertThatThrownBy(() -> editions.defaultEditionOf(novelId)).isInstanceOf(EditionNotFoundException.class);
    }

    @Test
    void findsTheEditionAtAPageOfASourceFamily() {
        long novelId = EditionRepositoryTest.novel(entities, "saga");
        EditionResponse stored = editions.create(novelId, SAGA_AT_SOURCE, alice);

        editions.lockAddress(SAGA_AT_SOURCE.page());

        assertThat(editions.findAt(SAGA_AT_SOURCE.page())).contains(stored);
        assertThat(editions.findAt(new SourcePage(SOURCE, "/roman/autre"))).isEmpty();
        assertThat(editions.findAt(new SourcePage("other", "/roman/saga"))).isEmpty();
        assertThat(editions.findKnown(List.of())).isEmpty();
    }

    @Test
    void onlyTheCreatorOfAnEditionWritesTheFieldsOfItsWorkAndOnlyOnceTheIntervalPassed() {
        long bruno = EditionRepositoryTest.member(entities, "bruno");
        Long editionId = editions.create(EditionRepositoryTest.novel(entities, "saga"), SAGA_AT_SOURCE, alice).id();

        assertThat(editions.takeFieldsWrite(editionId, alice, INTERVAL)).isFalse();
        reportedAgo(editionId, INTERVAL.plusMinutes(1));
        assertThat(editions.takeFieldsWrite(editionId, bruno, INTERVAL)).isFalse();
        assertThat(editions.takeFieldsWrite(editionId, alice, INTERVAL)).isTrue();
        assertThat(editions.takeFieldsWrite(editionId, alice, INTERVAL)).isFalse();
        assertThatThrownBy(() -> editions.takeFieldsWrite(-1L, alice, INTERVAL))
                .isInstanceOf(EditionNotFoundException.class);
    }

    /** The account of the reporter may be deleted while another member's report corrects the language. */
    @Test
    void aCorrectedLanguageLeavesTheReporterAsAnotherTransactionLeftIt() {
        long bruno = EditionRepositoryTest.member(entities, "bruno");
        Long editionId = editions.create(EditionRepositoryTest.novel(entities, "saga"), SAGA_AT_SOURCE, alice).id();
        entities.flush();
        entities.getEntityManager().createNativeQuery("UPDATE novel_editions SET reported_by = NULL WHERE id = :id")
                .setParameter("id", editionId)
                .executeUpdate();

        editions.correctLanguage(editionId, "en");
        reportedAgo(editionId, INTERVAL.plusMinutes(1));

        assertThat(editions.requireEdition(editionId).language()).isEqualTo("en");
        assertThat(editions.takeFieldsWrite(editionId, bruno, INTERVAL)).isTrue();
    }

    @Test
    void aWorkKeepsItsOwnEditionAsDefaultWhenAMergeBringsInAnOlderOne() {
        long absorbed = EditionRepositoryTest.novel(entities, "absorbed");
        long kept = EditionRepositoryTest.novel(entities, "kept");
        EditionResponse older = editions.create(absorbed, new SourceAddress(SOURCE, "/roman/absorbed", "fr"), alice);
        EditionResponse own = editions.create(kept, new SourceAddress("other", "/kept", "en"), alice);
        entities.flush();

        editions.moveEditions(absorbed, kept);
        entities.clear();

        assertThat(editions.editionsOf(kept)).extracting(EditionResponse::id).containsExactly(own.id(), older.id());
        assertThat(editions.defaultEditionOf(kept)).isEqualTo(own.id());
        assertThat(editions.editionsOf(absorbed)).isEmpty();
    }

    private void reportedAgo(Long editionId, Duration age) {
        entities.flush();
        entities.getEntityManager()
                .createNativeQuery("UPDATE novel_editions SET last_reported_at = now() - make_interval(secs => :age) "
                        + "WHERE id = :id")
                .setParameter("age", age.toSeconds())
                .setParameter("id", editionId)
                .executeUpdate();
        entities.clear();
    }
}
