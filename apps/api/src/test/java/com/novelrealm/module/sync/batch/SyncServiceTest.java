package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import com.novelrealm.module.sync.change.SyncChangedEvent;
import com.novelrealm.module.sync.exchange.SyncRequest;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncCategoryPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFavorite;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFinished;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFlag;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNumber;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncNovelPull;
import com.novelrealm.platform.web.ApiException;

@RecordApplicationEvents
class SyncServiceTest extends SyncServiceFixtureTest {

    @Autowired
    private ApplicationEvents events;

    @Test
    void answersTheEchoOfEveryEntryTheBatchNamed() {
        Device phone = new Device(PHONE);
        SyncChapterPush read = new SyncChapterPush("/saga/1", "One", 1, new SyncFlag(true, 300), null, null, null,
                null, 0, null);

        SyncResponse answer = phone.send(new Batch().novel(withChapters(withFavorite(novel("/saga"), 10, 200),
                read)));

        SyncNovelPull saga = only(answer.novels(), "/saga");
        assertThat(answer.appliedBatch()).isEqualTo(phone.lastBatch);
        assertThat(answer.reset()).isFalse();
        assertThat(answer.more()).isFalse();
        assertThat(answer.rejected()).isEmpty();
        assertThat(answer.serverTime()).isPositive();
        assertThat(saga.favorite()).isEqualTo(new SyncFavorite(10L, 200));
        assertThat(saga.chapters()).singleElement().satisfies(chapter -> {
            assertThat(chapter.read()).isEqualTo(new SyncFlag(true, 300));
            assertThat(chapter.name()).isEqualTo("One");
        });

        assertThat(events.stream(SyncChangedEvent.class)).containsExactly(new SyncChangedEvent(account, PHONE));
    }

    @Test
    void refusesABatchBuiltForAnotherAccount() {
        SyncRequest other = new SyncRequest(account + 1, PHONE, UUID.randomUUID(), null, null, 1L, List.of(),
                List.of(), List.of(), List.of());

        assertThatThrownBy(() -> service.sync(EMAIL, other))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).code().name())
                .isEqualTo("SYNC_ACCOUNT_MISMATCH");
    }

    @Test
    void refusesABatchWhoseNovelsHoldMoreChaptersThanOneBatchMay() {
        SyncNovelPush full = withChapters(novel("/full"),
                Collections.nCopies(SyncRequest.MAX_CHAPTERS, chapter("/c")).toArray(SyncChapterPush[]::new));
        SyncRequest request = new SyncRequest(account, PHONE, UUID.randomUUID(), null, null, 1L,
                List.of(full, withChapters(novel("/more"), chapter("/c"))), List.of(), List.of(), List.of());

        assertThatThrownBy(() -> service.sync(EMAIL, request))
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> {
                    assertThat(((ApiException) exception).code().name()).isEqualTo("SYNC_BATCH_TOO_LARGE");
                    assertThat(((ApiException) exception).args()).isEqualTo(Map.of("max", SyncRequest.MAX_CHAPTERS));
                });
    }

    @Test
    void theLaterStampWinsAndTheEchoTellsTheDeviceThatLost() {
        new Device(TABLET).send(new Batch().novel(withNotes(novel("/saga"), "tablet", 200)));

        SyncResponse answer = new Device(PHONE).send(new Batch().novel(withNotes(novel("/saga"), "phone", 100)));

        assertThat(only(answer.novels(), "/saga").notes()).isEqualTo(new SyncText("tablet", 200));
    }

    @Test
    void anEqualStampFallsToTheGreaterDeviceIdWhicheverSyncsFirst() {
        new Device(PHONE).send(new Batch().novel(withNotes(novel("/first"), "phone", 100)));
        SyncResponse tabletLast = new Device(TABLET).send(new Batch().novel(withNotes(novel("/first"), "tablet",
                100)));
        new Device(TABLET).send(new Batch().novel(withNotes(novel("/second"), "tablet", 100)));
        SyncResponse phoneLast = new Device(PHONE).send(new Batch().novel(withNotes(novel("/second"), "phone",
                100)));

        assertThat(only(tabletLast.novels(), "/first").notes()).isEqualTo(new SyncText("tablet", 100));
        assertThat(only(phoneLast.novels(), "/second").notes()).isEqualTo(new SyncText("tablet", 100));
    }

    @Test
    void anEqualStampFallsToTheDeviceThatSetTheGroupWhateverAnotherGroupOfTheRowChangedSince() {
        Device high = new Device(UUID.fromString("f0000000-0000-4000-8000-000000000000"));
        Device middle = new Device(UUID.fromString("80000000-0000-4000-8000-000000000000"));
        Device low = new Device(UUID.fromString("10000000-0000-4000-8000-000000000000"));
        UUID shelf = UUID.randomUUID();
        high.send(new Batch()
                .novel(withChapters(withFavorite(novel("/saga"), 1, 100), marks(new SyncFlag(true, 100), null)))
                .category(new SyncCategoryPush(shelf, new SyncText("High", 100), null, null, null)));
        low.send(new Batch()
                .novel(withChapters(withNotes(novel("/saga"), "later", 200), marks(null, new SyncFlag(true, 200))))
                .category(new SyncCategoryPush(shelf, null, new SyncNumber(3, 200), null, null)));

        SyncResponse answer = middle.send(new Batch()
                .novel(withChapters(removedFromLibrary(novel("/saga"), 100), marks(new SyncFlag(false, 100), null)))
                .category(new SyncCategoryPush(shelf, new SyncText("Middle", 100), null, null, null)));

        SyncNovelPull saga = only(answer.novels(), "/saga");
        assertThat(saga.favorite()).isEqualTo(new SyncFavorite(1L, 100));
        assertThat(saga.chapters()).singleElement()
                .satisfies(chapter -> assertThat(chapter.read()).isEqualTo(new SyncFlag(true, 100)));
        assertThat(answer.categories()).singleElement()
                .satisfies(category -> assertThat(category.name()).isEqualTo(new SyncText("High", 100)));
    }

    @Test
    void everyFinishOfAChapterIsKeptOnceThoseOfAChangeThatLostIncluded() {
        Device phone = new Device(PHONE);
        phone.send(new Batch().novel(withChapters(novel("/saga"), finished(3_000, List.of(1_000L, 3_000L)))));

        // Sent again under another batch, then by an app that tells its last finish alone, as 1.11.0 does.
        phone.send(new Batch().novel(withChapters(novel("/saga"), finished(3_000, List.of(1_000L, 3_000L)))));
        new Device(TABLET).send(new Batch().novel(withChapters(novel("/saga"), finished(2_000, null))));

        assertThat(jdbc.sql("SELECT extract(epoch FROM finished_at) FROM member_chapter_finish ORDER BY finished_at")
                .query(Integer.class).list()).containsExactly(1, 2, 3);
        assertThat(jdbc.sql("SELECT extract(epoch FROM finished_at) FROM member_chapter").query(Integer.class)
                .single()).isEqualTo(3);
    }

    @Test
    void aNovelAddedAgainKeepsItsFirstEntryDate() {
        new Device(PHONE).send(new Batch().novel(withFavorite(novel("/saga"), 10, 100)));

        SyncResponse answer = new Device(TABLET).send(new Batch().novel(withFavorite(novel("/saga"), 50, 200)));

        assertThat(only(answer.novels(), "/saga").favorite()).isEqualTo(new SyncFavorite(10L, 200));
    }

    @Test
    void aPullThatChangesNothingTellsNoOtherDevice() {
        Device phone = new Device(PHONE);

        SyncResponse answer = phone.send(new Batch());

        assertThat(answer.novels()).isEmpty();
        assertThat(answer.cursor()).isNotBlank();
        assertThat(events.stream(SyncChangedEvent.class)).isEmpty();
    }

    private static SyncChapterPush marks(@Nullable SyncFlag read, @Nullable SyncFlag bookmark) {
        return new SyncChapterPush("/saga/1", "One", 1, read, bookmark, null, null, null, 0, null);
    }

    private static SyncNovelPush removedFromLibrary(SyncNovelPush novel, long at) {
        return new SyncNovelPush(novel.source(), novel.url(), novel.snapshot(), new SyncFavorite(null, at),
                novel.notes(), novel.chapterFlags(), novel.movedTo(), novel.customCover(), novel.categories(),
                novel.chapters());
    }

    private static SyncChapterPush finished(long at, @Nullable List<Long> finishes) {
        return new SyncChapterPush("/saga/1", "One", 1, null, null, new SyncFinished(at, at), null, null, 0, finishes);
    }
}
