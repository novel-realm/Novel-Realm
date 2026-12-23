package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.novelrealm.module.sync.exchange.SyncRequest.SyncCategoryPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFlag;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMembership;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncReading;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncCategoryPull;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncChapterPull;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncNovelPull;

/**
 * Devices that change the same chapters and categories in any order, clears of the history and renames that merge two
 * categories included, end with what the server holds once each pulled after the last change. A device knows only
 * what the server answered it, so a row the server changed without the device seeing it shows as a difference.
 */
class SyncConvergenceGateTest extends SyncServiceFixtureTest {

    private static final int DEVICES = 3;
    private static final int STEPS = 90;
    private static final List<String> NOVELS = List.of("/saga", "/epic");
    private static final List<String> NAMES = List.of("Fantasy", "Old", "Later");

    private long clock = 1_000;

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6})
    void devicesThatClearAndMergeConvergeOnTheServersState(long seed) {
        Random random = new Random(seed);
        List<Replica> replicas = new ArrayList<>();

        for (int index = 0; index < DEVICES; index++) {
            replicas.add(new Replica(new Device(UUID.fromString("00000000-0000-4000-8000-00000000010" + index))));
        }

        for (int step = 0; step < STEPS; step++) {
            Replica replica = replicas.get(random.nextInt(DEVICES));
            replica.take(replica.device.send(change(replica, random)));
        }

        for (int round = 0; round < 2; round++) {
            replicas.forEach(replica -> replica.device.pullAll().forEach(replica::take));
        }

        Replica server = new Replica(new Device(UUID.randomUUID()));
        server.device.pullAll().forEach(server::take);

        assertThat(replicas).allSatisfy(replica -> assertThat(replica.state()).isEqualTo(server.state()));
    }

    private Batch change(Replica replica, Random random) {
        String novel = NOVELS.get(random.nextInt(NOVELS.size()));
        String chapter = novel + "/" + (1 + random.nextInt(3));
        long at = clock += 1 + random.nextInt(5);

        return switch (random.nextInt(8)) {
            case 0 -> new Batch().novel(withChapters(novel(novel), new SyncChapterPush(chapter, "Chapter", 1,
                    new SyncFlag(random.nextBoolean(), at), null, null, null, null, 0, null)));
            case 1 -> new Batch().novel(withChapters(novel(novel), new SyncChapterPush(chapter, "Chapter", 1, null,
                    new SyncFlag(random.nextBoolean(), at), null, null, null, 0, null)));
            case 2 -> new Batch().novel(withChapters(novel(novel), new SyncChapterPush(chapter, "Chapter", 1, null,
                    null, null, null, new SyncReading(at, at), 0, null)));
            case 3 -> new Batch().clear(new SyncHistoryClear(random.nextBoolean() ? "*" : SOURCE + "|" + novel, at));
            case 4 -> new Batch().category(new SyncCategoryPush(replica.someCategory(random),
                    new SyncText(NAMES.get(random.nextInt(NAMES.size())), at), null, null, null));
            case 5 -> new Batch().novel(withMemberships(novel(novel),
                    new SyncMembership(replica.someCategory(random), random.nextBoolean(), at)));
            case 6 -> random.nextInt(4) == 0
                    ? new Batch().category(new SyncCategoryPush(replica.someCategory(random), null, null, null, at))
                    : new Batch();
            default -> new Batch();
        };
    }

    /** What one device knows of the account: only what the server answered it, each row as last answered. */
    private static final class Replica {

        final Device device;
        final Map<String, String> rows = new HashMap<>();
        final List<UUID> categories = new ArrayList<>();

        Replica(Device device) {
            this.device = device;
        }

        void take(SyncResponse answer) {
            for (SyncNovelPull novel : answer.novels()) {
                novel.categories().forEach(membership -> rows.put("member " + novel.url() + " " + membership.uuid(),
                        String.valueOf(membership.member())));

                for (SyncChapterPull chapter : novel.chapters()) {
                    rows.put("chapter " + chapter.url(), chapter.read() + " " + chapter.bookmark() + " "
                            + chapter.history());
                }
            }

            for (SyncCategoryPull category : answer.categories()) {
                rows.put("category " + category.uuid(), category.name() + " " + (category.deletedAt() != null));

                if (!categories.contains(category.uuid())) {
                    categories.add(category.uuid());
                }
            }
        }

        /** A category this device knows, or a new one it creates. */
        UUID someCategory(Random random) {
            if (categories.isEmpty() || random.nextInt(3) == 0) {
                UUID created = new UUID(random.nextLong(), random.nextLong());
                categories.add(created);

                return created;
            }

            return categories.get(random.nextInt(categories.size()));
        }

        Map<String, String> state() {
            return Map.copyOf(rows);
        }
    }
}
