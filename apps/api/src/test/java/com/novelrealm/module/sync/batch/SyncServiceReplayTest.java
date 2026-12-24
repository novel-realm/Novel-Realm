package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Objects;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.sync.exchange.SyncRequest.SyncCategoryPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFavorite;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMembership;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncReading;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncClamped;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncGroup;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncNovelPull;
import com.novelrealm.module.sync.merge.SyncMergeService;

/** A batch sent again, a stamp from a clock ahead, a device the server lost track of, and the clears of the history. */
class SyncServiceReplayTest extends SyncServiceFixtureTest {

    @Test
    void aBatchSentAgainAfterItsAnswerWasLostAddsItsReadingTimeOnce() {
        Device phone = new Device(PHONE);
        UUID batch = UUID.randomUUID();
        Batch reading = new Batch().novel(withChapters(novel("/saga"), reading("/saga/1", 1_000)));

        phone.send(reading, batch);
        phone.lastBatch = null;
        SyncResponse again = phone.send(reading, batch);

        assertThat(again.appliedBatch()).isEqualTo(batch);
        assertThat(again.reset()).isFalse();
        assertThat(only(again.novels(), "/saga").chapters()).singleElement()
                .satisfies(chapter -> assertThat(chapter.durationTotal()).isEqualTo(1_000));
        assertThat(jdbc.sql("SELECT read_duration_ms FROM member_reading_day").query(Long.class).list())
                .containsExactly(1_000L);
        assertThat(seqOf()).isEqualTo(2);
    }

    @Test
    void aBatchSentAgainAfterItsAnswerWasLostIsRefusedByTheQuotasAgain() {
        jdbc.sql("""
                INSERT INTO member_novel (user_id, source, address, title, seq)
                SELECT :user, 'romans', '/n/' || n, 'Saga', n FROM generate_series(1, 50000) n
                """).param("user", account).update();
        jdbc.sql("""
                INSERT INTO member_category (user_id, uuid, name, position, seq)
                SELECT :user, gen_random_uuid(), '', 0, 50000 + n FROM generate_series(1, 1000) n
                """).param("user", account).update();
        jdbc.sql("INSERT INTO member_sync_state (user_id, last_seq) VALUES (:user, 51000)").param("user", account)
                .update();
        UUID shelf = UUID.randomUUID();
        Device phone = new Device(PHONE);
        phone.cursor = "i.51000.51000.0";
        UUID batch = UUID.randomUUID();
        Batch refused = new Batch().novel(novel("/new"))
                .category(new SyncCategoryPush(shelf, new SyncText("Shelf", 10), null, null, null))
                .novel(withMemberships(novel("/n/1"), new SyncMembership(shelf, true, 10)));

        SyncResponse first = phone.send(refused, batch);
        phone.lastBatch = null;
        SyncResponse again = phone.send(refused, batch);

        assertThat(first.rejected()).hasSize(3);
        assertThat(again.rejected()).containsExactlyInAnyOrderElementsOf(first.rejected());
        assertThat(again.rejected()).allSatisfy(rejection -> assertThat(rejection.retryable()).isTrue());
    }

    @Test
    void aStampFarAheadOfTheServersClockIsLoweredToItAndReported() {
        long ahead = System.currentTimeMillis() + 3_600_000;

        SyncResponse answer = new Device(PHONE).send(new Batch().novel(withFavorite(novel("/saga"), 1, ahead)));

        long kept = Objects.requireNonNull(only(answer.novels(), "/saga").favorite()).at();
        assertThat(kept).isLessThan(ahead).isLessThanOrEqualTo(answer.serverTime());
        assertThat(answer.clamped()).containsExactly(
                new SyncClamped(SyncGroup.FAVORITE, SOURCE, "/saga", null, null, null));
    }

    @Test
    void aStampWithinTheToleranceOfTheServersClockIsKept() {
        long ahead = System.currentTimeMillis() + SyncMergeService.CLOCK_TOLERANCE_MILLIS / 2;

        SyncResponse answer = new Device(PHONE).send(new Batch().novel(withFavorite(novel("/saga"), 1, ahead)));

        assertThat(only(answer.novels(), "/saga").favorite()).isEqualTo(new SyncFavorite(1L, ahead));
        assertThat(answer.clamped()).isEmpty();
    }

    @Test
    void aDeviceThatNamesABatchTheServerNeverKeptStartsOverAndNothingApplies() {
        Device phone = new Device(PHONE);
        phone.lastBatch = UUID.randomUUID();
        phone.cursor = "i.0.0.0";

        SyncResponse answer = phone.send(new Batch().novel(novel("/saga")));
        SyncResponse over = phone.send(new Batch().novel(novel("/saga")));

        assertThat(answer.reset()).isTrue();
        assertThat(answer.novels()).isEmpty();
        assertThat(over.reset()).isFalse();
        assertThat(only(over.novels(), "/saga").url()).isEqualTo("/saga");
    }

    @Test
    void aCursorTheServerDidNotWriteStartsOver() {
        Device phone = new Device(PHONE);
        phone.cursor = "i.99.99.0";

        assertThat(phone.send(new Batch().novel(novel("/saga"))).reset()).isTrue();

        phone.cursor = "not a cursor";

        assertThat(phone.send(new Batch()).reset()).isTrue();
    }

    @Test
    void aDeviceThatKeepsItsLastBatchGoesOnWithoutStartingOver() {
        Device phone = new Device(PHONE);
        phone.send(new Batch().novel(novel("/saga")));
        new Device(TABLET).send(new Batch().novel(novel("/other")));

        SyncResponse next = phone.send(new Batch());

        assertThat(next.reset()).isFalse();
        assertThat(next.novels()).extracting(SyncNovelPull::url).containsExactly("/other");
    }

    @Test
    void aClearOfTheHistoryWinsOverAnOlderReadingAPhonePushesLate() {
        Device phone = new Device(PHONE);
        phone.send(new Batch().novel(withChapters(novel("/saga"), readAt("/saga/1", 100))));
        new Device(TABLET).send(new Batch().clear(new SyncHistoryClear("*", 200)));

        SyncResponse late = phone.send(new Batch().novel(withChapters(novel("/saga"), readAt("/saga/2", 150))));
        SyncResponse newer = phone.send(new Batch().novel(withChapters(novel("/saga"), readAt("/saga/3", 250))));

        assertThat(only(late.novels(), "/saga").chapters())
                .filteredOn(chapter -> chapter.url().equals("/saga/2")).singleElement()
                .satisfies(chapter -> assertThat(chapter.history()).isEqualTo(new SyncReading(null, 200)));
        assertThat(only(late.novels(), "/saga").chapters())
                .filteredOn(chapter -> chapter.url().equals("/saga/1")).singleElement()
                .satisfies(chapter -> assertThat(chapter.history()).isEqualTo(new SyncReading(null, 200)));
        assertThat(only(newer.novels(), "/saga").chapters()).singleElement()
                .satisfies(chapter -> assertThat(chapter.history()).isEqualTo(new SyncReading(250L, 250)));
    }

    private long seqOf() {
        return jdbc.sql("SELECT last_seq FROM member_sync_state WHERE user_id = :user").param("user", account)
                .query(Long.class).single();
    }

    private static SyncChapterPush reading(String url, long duration) {
        return new SyncChapterPush(url, "", 1, null, null, null, null, null, duration, null);
    }

    private static SyncChapterPush readAt(String url, long at) {
        return new SyncChapterPush(url, "", 1, null, null, null, null, new SyncReading(at, at), 0, null);
    }
}
