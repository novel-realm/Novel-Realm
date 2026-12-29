package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.sync.exchange.SyncRejectionKind;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncCategoryPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMembership;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMove;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncPreference;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncSnapshot;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncEntity;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncChapterPull;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncNovelPull;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncRejection;

/** The checks of a batch: what is cut, what is dropped, what is refused alone, and the quotas. */
class SyncServiceValidationTest extends SyncServiceFixtureTest {

    private static final String LONG = "x".repeat(300);

    @Test
    void aSnapshotIsCutToItsColumnsAndKeepsACoverOnlyOnItsSource() {
        SyncResponse answer = new Device(PHONE).send(new Batch()
                .novel(withSnapshot(novel("/long"), new SyncSnapshot(LONG, LONG, "https://" + SOURCE_HOST + "/c.jpg",
                        1)))
                .novel(withSnapshot(novel("/elsewhere"), new SyncSnapshot("Saga", null, "https://evil.example/c.jpg",
                        null)))
                .novel(withSnapshot(novel("/relative"), new SyncSnapshot("Saga", null, "/covers/c.jpg", null)))
                .category(new SyncCategoryPush(UUID.randomUUID(), new SyncText(LONG, 10), null, null, null)));

        SyncSnapshot cut = only(answer.novels(), "/long").snapshot();
        assertThat(cut.title()).hasSize(255);
        assertThat(cut.author()).hasSize(255);
        assertThat(cut.cover()).isEqualTo("https://" + SOURCE_HOST + "/c.jpg");
        assertThat(only(answer.novels(), "/elsewhere").snapshot().cover()).isNull();
        assertThat(only(answer.novels(), "/relative").snapshot().cover()).isEqualTo("/covers/c.jpg");
        assertThat(answer.categories()).singleElement()
                .satisfies(category -> assertThat(category.name()).isEqualTo(new SyncText("x".repeat(100), 10)));
        assertThat(answer.rejected()).isEmpty();
    }

    @Test
    void aCoverOnASubdomainOfItsSourceIsKeptAndALookalikeHostIsNot() {
        SyncResponse answer = new Device(PHONE).send(new Batch()
                .novel(withSnapshot(novel("/cdn"), new SyncSnapshot("Saga", null,
                        "https://cdn." + SOURCE_HOST + "/c.jpg", null)))
                .novel(withSnapshot(novel("/lookalike"), new SyncSnapshot("Saga", null,
                        "https://not" + SOURCE_HOST + "/c.jpg", null)))
                .novel(withSnapshot(novel("/suffix"), new SyncSnapshot("Saga", null,
                        "https://" + SOURCE_HOST + ".evil.example/c.jpg", null))));

        assertThat(only(answer.novels(), "/cdn").snapshot().cover()).isEqualTo("https://cdn." + SOURCE_HOST + "/c.jpg");
        assertThat(only(answer.novels(), "/lookalike").snapshot().cover()).isNull();
        assertThat(only(answer.novels(), "/suffix").snapshot().cover()).isNull();
    }

    @Test
    void aSnapshotWithoutACoverTheServerKeepsLeavesTheCoverItHolds() {
        Device phone = new Device(PHONE);
        String held = "https://" + SOURCE_HOST + "/c.jpg";
        String newer = "https://" + SOURCE_HOST + "/d.jpg";

        phone.send(new Batch().novel(withSnapshot(novel("/saga"), new SyncSnapshot("Saga", null, held, 1))));
        SyncResponse refused = phone.send(new Batch().novel(withSnapshot(novel("/saga"),
                new SyncSnapshot("Saga II", "Vale", "https://evil.example/c.jpg", 2))));
        SyncResponse missing = phone.send(new Batch().novel(withSnapshot(novel("/saga"),
                new SyncSnapshot("Saga III", "Vale", null, 2))));
        SyncResponse replaced = phone.send(new Batch().novel(withSnapshot(novel("/saga"),
                new SyncSnapshot("Saga III", "Vale", newer, 2))));

        assertThat(only(refused.novels(), "/saga").snapshot()).isEqualTo(new SyncSnapshot("Saga II", "Vale", held, 2));
        assertThat(only(missing.novels(), "/saga").snapshot()).isEqualTo(new SyncSnapshot("Saga III", "Vale", held, 2));
        assertThat(only(replaced.novels(), "/saga").snapshot().cover()).isEqualTo(newer);
    }

    @Test
    void aSourceKeyTheIndexDoesNotListIsKeptAndAMalformedOneIsRefusedAlone() {
        SyncNovelPush unknown = new SyncNovelPush("disparu", "/saga", new SyncSnapshot("Saga", null,
                "https://disparu.example/c.jpg", null), null, null, null, null, null, List.of(),
                List.of());
        SyncNovelPush malformed = new SyncNovelPush("Not A Key", "/saga", unknown.snapshot(), null, null, null, null,
                null, List.of(), List.of());

        SyncResponse answer = new Device(PHONE).send(new Batch().novel(unknown).novel(malformed)
                .novel(novel("https://romans.example/full")));

        assertThat(answer.novels()).extracting(SyncNovelPull::source).containsExactly("disparu");
        assertThat(answer.novels().getFirst().snapshot().cover()).isNull();
        assertThat(answer.rejected()).extracting(SyncRejection::entity, SyncRejection::source, SyncRejection::reason,
                        SyncRejection::retryable)
                .containsExactlyInAnyOrder(
                        tuple(SyncEntity.NOVEL, "Not A Key",
                                SyncRejectionKind.SYNC_SOURCE_INVALID, false),
                        tuple(SyncEntity.NOVEL, SOURCE,
                                SyncRejectionKind.SYNC_ADDRESS_INVALID, false));
    }

    @Test
    void notesTooLongRefuseTheWholeNovelSoThatItsReadingTimeAppliesOnceTheNotesAreCut() {
        Device phone = new Device(PHONE);
        SyncChapterPush read = new SyncChapterPush("/saga/1", "One", 1, null, null, null, null, null, 100, null);

        SyncResponse refused = phone.send(new Batch()
                .novel(withChapters(withFavorite(withNotes(novel("/saga"), "n".repeat(10_001), 100), 1, 100), read)));
        SyncResponse cut = phone.send(new Batch()
                .novel(withChapters(withFavorite(withNotes(novel("/saga"), "short", 110), 1, 100), read)));

        assertThat(refused.novels()).isEmpty();
        assertThat(refused.rejected()).singleElement().satisfies(rejection -> {
            assertThat(rejection.entity()).isEqualTo(SyncEntity.NOVEL);
            assertThat(rejection.reason()).isEqualTo(SyncRejectionKind.SYNC_NOTES_TOO_LONG);
        });

        assertThat(only(cut.novels(), "/saga").chapters()).singleElement()
                .satisfies(chapter -> assertThat(chapter.durationTotal()).isEqualTo(100));
    }

    @Test
    void aChapterWhoseTitleMakesItsAddressLongIsKeptUpToWhatItsIndexHolds() {
        String longest = "/saga/" + "%E7%AB%A0".repeat(221) + "12345";
        String tooLong = "/saga/" + "\u7AE0".repeat(700);

        SyncResponse answer = new Device(PHONE).send(new Batch()
                .novel(withChapters(novel("/saga"), chapter(longest), chapter(tooLong))));

        assertThat(only(answer.novels(), "/saga").chapters()).extracting(SyncChapterPull::url).containsExactly(longest);
        assertThat(answer.rejected()).extracting(SyncRejection::entity, SyncRejection::chapterUrl)
                .containsExactly(tuple(SyncEntity.CHAPTER, tooLong));
    }

    @Test
    void aClearOfAMalformedAddressIsRefusedAsAClear() {
        SyncResponse answer = new Device(PHONE).send(new Batch().clear(new SyncHistoryClear(SOURCE + "|saga", 10)));

        assertThat(answer.rejected()).extracting(SyncRejection::entity, SyncRejection::reason)
                .containsExactly(tuple(SyncEntity.HISTORY_CLEAR, SyncRejectionKind.SYNC_ADDRESS_INVALID));
    }

    @Test
    void aMoveToAMalformedAddressRefusesTheWholeNovel() {
        SyncNovelPush saga = withChapters(novel("/saga"), chapter("/saga/1"));
        SyncNovelPush moved = new SyncNovelPush(saga.source(), saga.url(), saga.snapshot(), null, null, null,
                new SyncMove(SOURCE, "https://romans.example/elsewhere", 100), null, List.of(), saga.chapters());

        SyncResponse answer = new Device(PHONE).send(new Batch().novel(moved));

        assertThat(answer.novels()).isEmpty();
        assertThat(answer.rejected()).extracting(SyncRejection::entity, SyncRejection::reason)
                .containsExactly(tuple(SyncEntity.NOVEL, SyncRejectionKind.SYNC_ADDRESS_INVALID));
    }

    @Test
    void aSettingThatIsNotJsonTooLongOrOffTheSyncedListIsRefusedAlone() {
        SyncResponse answer = new Device(PHONE).send(new Batch()
                .preference(new SyncPreference("reader.fontId", "{not json", 10))
                .preference(new SyncPreference("reader.themeId", "\"" + "t".repeat(300) + "\"", 10))
                .preference(new SyncPreference("anything.at.all", "1", 10))
                .preference(new SyncPreference("reader.fontSize", "16", 10)));

        assertThat(answer.preferences()).singleElement()
                .satisfies(preference -> assertThat(preference.key()).isEqualTo("reader.fontSize"));
        assertThat(answer.rejected()).extracting(SyncRejection::preferenceKey)
                .containsExactlyInAnyOrder("reader.fontId", "reader.themeId", "anything.at.all");
        assertThat(answer.rejected()).allSatisfy(rejection -> assertThat(rejection.reason())
                .isEqualTo(SyncRejectionKind.SYNC_PREFERENCE_INVALID));
    }

    @Test
    void theAccentAnOlderAppStillSendsIsTaken() {
        SyncResponse answer = new Device(PHONE).send(new Batch()
                .preference(new SyncPreference("accent", "\"violet\"", 10)));

        assertThat(answer.preferences()).extracting(SyncPreference::key).containsExactly("accent");
        assertThat(answer.rejected()).isEmpty();
    }

    @Test
    void aNewNovelPastTheQuotaIsRefusedForLaterAndAKnownOneStillApplies() {
        jdbc.sql("""
                INSERT INTO member_novel (user_id, source, address, title, seq)
                SELECT :user, 'romans', '/n/' || n, 'Saga', n FROM generate_series(1, 50000) n
                """).param("user", account).update();
        jdbc.sql("INSERT INTO member_sync_state (user_id, last_seq) VALUES (:user, 50000)").param("user", account)
                .update();

        Device phone = new Device(PHONE);
        phone.cursor = "i.50000.50000.0";

        SyncResponse answer = phone.send(new Batch().novel(novel("/new"))
                .novel(withNotes(novel("/n/1"), "still", 100)));

        assertThat(answer.novels()).extracting(SyncNovelPull::url).containsExactly("/n/1");
        assertThat(only(answer.novels(), "/n/1").notes()).isEqualTo(new SyncText("still", 100));
        assertThat(answer.rejected()).singleElement().satisfies(rejection -> {
            assertThat(rejection.url()).isEqualTo("/new");
            assertThat(rejection.reason()).isEqualTo(SyncRejectionKind.SYNC_QUOTA_REACHED);
            assertThat(rejection.retryable()).isTrue();
        });
    }

    @Test
    void aNewCategoryPastTheQuotaIsRefusedForLaterWithTheNovelsFiledUnderIt() {
        jdbc.sql("""
                INSERT INTO member_category (user_id, uuid, name, position, seq)
                SELECT :user, gen_random_uuid(), '', 0, n FROM generate_series(1, 1000) n
                """).param("user", account).update();
        jdbc.sql("INSERT INTO member_sync_state (user_id, last_seq) VALUES (:user, 1000)").param("user", account)
                .update();
        UUID shelf = UUID.randomUUID();
        Device phone = new Device(PHONE);
        phone.cursor = "i.1000.1000.0";

        SyncResponse answer = phone.send(new Batch()
                .category(new SyncCategoryPush(shelf, new SyncText("Shelf", 10), null, null, null))
                .novel(withMemberships(novel("/saga"), new SyncMembership(shelf, true, 10))));

        assertThat(answer.categories()).isEmpty();
        assertThat(answer.novels()).isEmpty();
        assertThat(answer.rejected()).extracting(SyncRejection::entity, SyncRejection::categoryUuid,
                        SyncRejection::reason, SyncRejection::retryable)
                .containsExactlyInAnyOrder(
                        tuple(SyncEntity.CATEGORY, shelf, SyncRejectionKind.SYNC_QUOTA_REACHED, true),
                        tuple(SyncEntity.NOVEL, shelf, SyncRejectionKind.SYNC_QUOTA_REACHED, true));
    }

    @Test
    void aClearOfANewNovelPastTheQuotaIsRefusedForLaterAndAClearOfTheWholeHistoryDropsTheOlderOnes() {
        jdbc.sql("""
                INSERT INTO member_history_clear (user_id, source, address, at, seq)
                SELECT :user, 'romans', '/n/' || n, 5, n FROM generate_series(1, 10000) n
                """).param("user", account).update();
        jdbc.sql("INSERT INTO member_sync_state (user_id, last_seq) VALUES (:user, 10000)").param("user", account)
                .update();
        Device phone = new Device(PHONE);
        phone.cursor = "i.10000.10000.0";

        SyncResponse refused = phone.send(new Batch().clear(new SyncHistoryClear(SOURCE + "|/new", 10))
                .clear(new SyncHistoryClear(SOURCE + "|/sent", 10)).novel(novel("/sent")));
        phone.send(new Batch().clear(new SyncHistoryClear("*", 20)));

        assertThat(refused.rejected()).extracting(SyncRejection::entity, SyncRejection::url, SyncRejection::reason)
                .containsExactlyInAnyOrder(
                        tuple(SyncEntity.HISTORY_CLEAR, "/new", SyncRejectionKind.SYNC_QUOTA_REACHED),
                        tuple(SyncEntity.HISTORY_CLEAR, "/sent", SyncRejectionKind.SYNC_QUOTA_REACHED),
                        tuple(SyncEntity.NOVEL, "/sent", SyncRejectionKind.SYNC_QUOTA_REACHED));

        assertThat(jdbc.sql("SELECT count(*) FROM member_history_clear WHERE user_id = :user")
                .param("user", account).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void valuesPastTheirColumnsAndEntriesSentTwiceApplyRatherThanFailingTheBatch() {
        UUID shelf = UUID.randomUUID();
        SyncNovelPush saga = withChapters(withSnapshot(novel("/saga"), new SyncSnapshot("Saga", null, null, 40_000)),
                new SyncChapterPush("/saga/1", "Chapter", 1e39, null, null, null, null, null, 0, null));

        SyncResponse answer = new Device(PHONE).send(new Batch()
                .category(new SyncCategoryPush(shelf, new SyncText("Old", 10), null, null, null))
                .category(new SyncCategoryPush(shelf, new SyncText("New", 20), null, null, null))
                .novel(withMemberships(saga, new SyncMembership(shelf, true, 10), new SyncMembership(shelf, false, 20)))
                .novel(withMemberships(novel("/saga"), new SyncMembership(shelf, true, 15))));

        assertThat(only(answer.novels(), "/saga").snapshot().status()).isNull();
        assertThat(only(answer.novels(), "/saga").chapters()).singleElement()
                .satisfies(chapter -> assertThat(chapter.number()).isEqualTo(-1));
        assertThat(answer.categories()).singleElement()
                .satisfies(category -> assertThat(category.name()).isEqualTo(new SyncText("New", 20)));
        assertThat(only(answer.novels(), "/saga").categories()).containsExactly(new SyncMembership(shelf, false, 20));
    }
}
