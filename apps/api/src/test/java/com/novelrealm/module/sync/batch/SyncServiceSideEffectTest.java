package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.sync.exchange.SyncRequest.SyncCategoryPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFlag;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMembership;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncReading;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncCategoryMerge;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncChapterPull;

/**
 * The rows a batch changes without naming them, the readings a clear of the history clears and the memberships a
 * merge of categories moves, reach the device that sent the batch with its next pull; a membership sent late follows
 * its category's merge.
 */
class SyncServiceSideEffectTest extends SyncServiceFixtureTest {

    private static final UUID OLD = UUID.fromString("00000000-0000-4000-8000-000000000201");
    private static final UUID FANTASY = UUID.fromString("00000000-0000-4000-8000-000000000202");

    @Test
    void theDeviceThatClearsTheHistoryReceivesTheMarkAnotherDeviceSetBefore() {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);
        phone.send(new Batch().novel(withChapters(novel("/saga"), chapter("/saga/1"))));
        tablet.pullAll();
        tablet.send(new Batch().novel(withChapters(novel("/saga"), new SyncChapterPush("/saga/1", "Chapter 1", 1,
                new SyncFlag(true, 100), null, null, null, new SyncReading(100L, 100), 0, null))));

        List<SyncResponse> answers = new ArrayList<>();
        answers.add(phone.send(new Batch().clear(new SyncHistoryClear("*", 200))));
        answers.addAll(phone.pullAll());

        assertThat(answers.getFirst().more()).isTrue();
        assertThat(answers).flatExtracting(SyncResponse::novels).flatExtracting(novel -> novel.chapters())
                .filteredOn(chapter -> chapter.url().equals("/saga/1"))
                .extracting(SyncChapterPull::read, SyncChapterPull::history)
                .contains(tuple(new SyncFlag(true, 100), new SyncReading(null, 200)));
    }

    @Test
    void theDeviceWhoseRenameMergedTwoCategoriesReceivesTheMergeAndTheMovedMemberships() {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);
        phone.send(new Batch().category(new SyncCategoryPush(OLD, new SyncText("Old", 100), null, null, null)));
        tablet.pullAll();
        tablet.send(new Batch().category(new SyncCategoryPush(FANTASY, new SyncText("Fantasy", 110), null, null, null))
                .novel(withMemberships(novel("/second"), new SyncMembership(FANTASY, true, 110))));

        List<SyncResponse> answers = new ArrayList<>();
        answers.add(phone.send(new Batch()
                .category(new SyncCategoryPush(OLD, new SyncText("Fantasy", 120), null, null, null))));
        answers.addAll(phone.pullAll());

        assertThat(answers).flatExtracting(SyncResponse::categoryMerges)
                .contains(new SyncCategoryMerge(FANTASY, OLD));
        assertThat(answers).flatExtracting(SyncResponse::novels).filteredOn(novel -> novel.url().equals("/second"))
                .flatExtracting(novel -> novel.categories()).extracting(SyncMembership::uuid).contains(OLD);
    }

    @Test
    void aMembershipSentAfterItsCategoryWasMergedGoesToTheCategoryItWentInto() {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);
        phone.send(new Batch().category(new SyncCategoryPush(OLD, new SyncText("Fantasy", 100), null, null, null)));
        tablet.send(new Batch().category(new SyncCategoryPush(FANTASY, new SyncText("Fantasy", 110), null, null, null)));

        List<SyncResponse> answers = new ArrayList<>();
        answers.add(tablet.send(new Batch()
                .novel(withMemberships(novel("/second"), new SyncMembership(FANTASY, true, 120)))));
        answers.addAll(tablet.pullAll());

        assertThat(answers).flatExtracting(SyncResponse::novels).filteredOn(novel -> novel.url().equals("/second"))
                .flatExtracting(novel -> novel.categories()).extracting(SyncMembership::uuid, SyncMembership::member)
                .contains(tuple(OLD, true));
    }

    @Test
    void aBatchThatChangesOnlyWhatItNamesLetsTheNextPullSkipItsSeqs() {
        Device phone = new Device(PHONE);

        SyncResponse answer = phone.send(new Batch().novel(withChapters(novel("/saga"), chapter("/saga/1"))));
        SyncResponse next = phone.send(new Batch());

        assertThat(answer.more()).isFalse();
        assertThat(next.novels()).isEmpty();
    }
}
