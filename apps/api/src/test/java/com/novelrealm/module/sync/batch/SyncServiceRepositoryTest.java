package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.novelrealm.module.sync.exchange.SyncRejectionKind;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFavorite;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMove;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncReading;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncSnapshot;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncChapterPull;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncEntity;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncNovelPull;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncRejection;

/** The novels of the sources of the repositories, which the index does not list, between two devices. */
class SyncServiceRepositoryTest extends SyncServiceFixtureTest {

    private static final String REPOSITORY_SOURCE = "lnreader:royalroad";
    private static final String COVER = "https://anywhere.example/a|b.jpg";

    @ParameterizedTest
    @ValueSource(strings = {"123", "novel/abc", "https://example.org/book?id=4", "/a|b", " /saga ", "\u7ae0/1"})
    void aNovelReachesTheOtherDeviceWithItsAddressesAsTheExtensionGivesThem(String address) {
        new Device(PHONE).send(new Batch().novel(withFavorite(withChapters(
                novelAt(REPOSITORY_SOURCE, address, null), chapter(address), chapter("2")), 100, 100)));

        SyncNovelPull pulled = only(new Device(TABLET).pullAll().getFirst().novels(), address);

        assertThat(pulled.source()).isEqualTo(REPOSITORY_SOURCE);
        assertThat(pulled.favorite()).isEqualTo(new SyncFavorite(100L, 100));
        assertThat(pulled.snapshot().cover()).isEqualTo(COVER);
        assertThat(pulled.chapters()).extracting(SyncChapterPull::url).containsExactlyInAnyOrder(address, "2");
    }

    @Test
    void theLongestNameTravelsAndAMalformedOneOrABadAddressIsRefusedAlone() {
        String longest = "lnreader:" + "a".repeat(191);

        SyncResponse answer = new Device(PHONE).send(new Batch().novel(novelAt(longest, "\uD83D\uDCD6".repeat(256), null))
                .novel(novelAt(longest + "a", "1", null)).novel(novelAt("lnreader:royal road", "2", null))
                .novel(novelAt("lnreader:royal:road", "3", null)).novel(novelAt("LNReader:royalroad", "4", null))
                .novel(novelAt(REPOSITORY_SOURCE, "5\n6", null)).novel(novelAt(REPOSITORY_SOURCE, "7".repeat(513), null)));

        assertThat(answer.novels()).extracting(SyncNovelPull::source).containsExactly(longest);
        assertThat(answer.rejected()).extracting(SyncRejection::reason).containsExactly(
                SyncRejectionKind.SYNC_SOURCE_INVALID, SyncRejectionKind.SYNC_SOURCE_INVALID,
                SyncRejectionKind.SYNC_SOURCE_INVALID, SyncRejectionKind.SYNC_SOURCE_INVALID,
                SyncRejectionKind.SYNC_ADDRESS_INVALID, SyncRejectionKind.SYNC_ADDRESS_INVALID);
    }

    @Test
    void aClearOfTheHistoryOfANovelWhoseAddressHoldsABarReachesTheOtherDevice() {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);
        SyncHistoryClear clear = new SyncHistoryClear(REPOSITORY_SOURCE + "|/a|b", 200);
        phone.send(new Batch().novel(withChapters(novelAt(REPOSITORY_SOURCE, "/a|b", null), readAt(100)))
                .novel(withChapters(novelAt(REPOSITORY_SOURCE, "/a", null), readAt(100))));
        tablet.pullAll();

        SyncResponse cleared = phone.send(new Batch().clear(clear)
                .clear(new SyncHistoryClear("lnreader:royal road|1", 200)));
        SyncResponse pulled = tablet.pullAll().getFirst();
        List<SyncNovelPull> fresh = new Device(PHONE).pullAll().getFirst().novels();

        assertThat(cleared.rejected()).extracting(SyncRejection::entity, SyncRejection::source)
                .containsExactly(tuple(SyncEntity.HISTORY_CLEAR, "lnreader:royal road"));
        assertThat(pulled.historyClears()).containsExactly(clear);
        assertThat(historyOf(fresh, "/a|b").readAt()).isNull();
        assertThat(historyOf(fresh, "/a").readAt()).isEqualTo(100);
    }

    @Test
    void aNovelMovesFromASiteToARepositoryAndBack() {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);

        phone.send(new Batch().novel(novelAt(SOURCE, "/saga", new SyncMove(REPOSITORY_SOURCE, "123", 100)))
                .novel(novelAt(REPOSITORY_SOURCE, "123", null)));
        SyncResponse moved = tablet.pullAll().getFirst();
        phone.send(new Batch().novel(novelAt(SOURCE, "/saga", new SyncMove(null, null, 200)))
                .novel(novelAt(REPOSITORY_SOURCE, "123", new SyncMove(SOURCE, "/saga", 200))));
        SyncResponse back = tablet.pullAll().getFirst();

        assertThat(only(moved.novels(), "/saga").movedTo()).isEqualTo(new SyncMove(REPOSITORY_SOURCE, "123", 100));
        assertThat(only(moved.novels(), "123").movedTo()).isNull();
        assertThat(only(back.novels(), "/saga").movedTo()).isEqualTo(new SyncMove(null, null, 200));
        assertThat(only(back.novels(), "123").movedTo()).isEqualTo(new SyncMove(SOURCE, "/saga", 200));
    }

    @Test
    void aMoveIsCheckedByTheRuleOfTheSourceItLeadsTo() {
        SyncResponse answer = new Device(PHONE).send(new Batch()
                .novel(novelAt(REPOSITORY_SOURCE, "1", new SyncMove(SOURCE, "123", 100)))
                .novel(novelAt(REPOSITORY_SOURCE, "2", new SyncMove("royal road", "/saga", 100))));

        assertThat(answer.novels()).isEmpty();
        assertThat(answer.rejected()).extracting(SyncRejection::url, SyncRejection::reason).containsExactly(
                tuple("1", SyncRejectionKind.SYNC_ADDRESS_INVALID), tuple("2", SyncRejectionKind.SYNC_SOURCE_INVALID));
    }

    private static SyncNovelPush novelAt(String source, String url, @Nullable SyncMove movedTo) {
        return new SyncNovelPush(source, url, new SyncSnapshot("Saga", null, COVER, null), null, null, null, movedTo,
                null, List.of(), List.of());
    }

    private static SyncChapterPush readAt(long at) {
        return new SyncChapterPush("1", "One", 1, null, null, null, null, new SyncReading(at, at), 0, null);
    }

    private static SyncReading historyOf(List<SyncNovelPull> novels, String url) {
        return Objects.requireNonNull(only(novels, url).chapters().getFirst().history());
    }
}
