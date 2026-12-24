package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncReading;

/** The days the reading time of a batch counts for. */
class SyncServiceReadingDayTest extends SyncServiceFixtureTest {

    private static final Instant LATE_MONDAY = Instant.parse("2026-12-07T23:59:59Z");
    private static final Instant EARLY_TUESDAY = Instant.parse("2026-12-08T00:00:01Z");

    @Autowired
    private ApplicationEventPublisher events;

    @Test
    void theTimeGoesToTheDayInUtcEachChapterWasLastRead() {
        new Device(PHONE).send(new Batch()
                .novel(withChapters(novel("/saga"), read("/saga/1", 1_000, LATE_MONDAY),
                        read("/saga/2", 200, LATE_MONDAY), read("/saga/3", 30, EARLY_TUESDAY)))
                .novel(withChapters(novel("/tale"), read("/tale/1", 4, LATE_MONDAY))));

        assertThat(days()).containsExactly("/saga 2026-12-07 1200", "/saga 2026-12-08 30", "/tale 2026-12-07 4");
    }

    @Test
    void theNextBatchesAddToTheDayWhicheverChangeWins() {
        new Device(PHONE).send(new Batch().novel(withChapters(novel("/saga"), read("/saga/1", 1_000, EARLY_TUESDAY))));

        new Device(TABLET).send(new Batch().novel(withChapters(novel("/saga"), read("/saga/1", 200, LATE_MONDAY))));
        new Device(PHONE).send(new Batch().novel(withChapters(novel("/saga"), read("/saga/1", 30, EARLY_TUESDAY))));

        assertThat(days()).containsExactly("/saga 2026-12-07 200", "/saga 2026-12-08 1030");
    }

    @Test
    void aReadingWithoutADateOrFromAClockAheadCountsToday() {
        Instant nextWeek = Instant.now().plus(Duration.ofDays(7));

        new Device(PHONE).send(new Batch().novel(withChapters(novel("/saga"), read("/saga/1", 1_000, null),
                read("/saga/2", 200, nextWeek))));

        assertThat(days()).containsExactly("/saga " + LocalDate.now(ZoneOffset.UTC) + " 1200");
    }

    @Test
    void aChapterThatAddsNoTimeKeepsNoDay() {
        new Device(PHONE).send(new Batch().novel(withChapters(novel("/saga"), read("/saga/1", 0, LATE_MONDAY),
                read("/saga/2", -5, LATE_MONDAY))));

        assertThat(days()).isEmpty();
    }

    @Test
    void aClearOfTheHistoryKeepsTheDaysAndTheAccountTakesThemWithIt() {
        Device phone = new Device(PHONE);
        phone.send(new Batch().novel(withChapters(novel("/saga"), read("/saga/1", 1_000, LATE_MONDAY))));

        phone.send(new Batch().clear(new SyncHistoryClear("*", System.currentTimeMillis())));

        assertThat(days()).containsExactly("/saga 2026-12-07 1000");

        events.publishEvent(new AccountDeletedEvent(account));

        assertThat(days()).isEmpty();
    }

    private List<String> days() {
        return jdbc.sql("""
                SELECT n.address || ' ' || d.day || ' ' || d.read_duration_ms
                FROM member_reading_day d JOIN member_novel n ON n.id = d.member_novel_id ORDER BY n.address, d.day
                """).query((row, index) -> row.getString(1)).list();
    }

    private static SyncChapterPush read(String url, long duration, @Nullable Instant at) {
        SyncReading reading = at == null ? null : new SyncReading(at.toEpochMilli(), at.toEpochMilli());

        return new SyncChapterPush(url, "", 1, null, null, null, null, reading, duration, null);
    }
}
