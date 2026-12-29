package com.novelrealm.module.sync.novel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import com.novelrealm.module.sync.exchange.SyncNovelId;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncCover;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFavorite;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMove;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNumber;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncSnapshot;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncGroup;
import com.novelrealm.module.sync.link.CatalogLinkRepository;
import com.novelrealm.module.sync.link.CatalogLinkRepository.EditionLink;
import com.novelrealm.module.sync.merge.SyncMergeService;
import com.novelrealm.module.sync.merge.SyncMergeService.RowMerge;
import com.novelrealm.module.sync.merge.SyncMergeService.Scope;

/**
 * Applies the novels of a batch: each group the latest change wins, the snapshot of the sheet is the one last sent,
 * with the cover already held when it names none, and the edition of the catalogue at the novel's address is cached on
 * its row once the catalogue holds it. A member holds at most {@value #MAX_NOVELS} novels: a new one past it is refused
 * until the member's library shrinks.
 */
@Service
public class NovelApplyService {

    static final int MAX_NOVELS = 50_000;

    private final MemberNovelRepository novels;
    private final CatalogLinkRepository links;
    private final SyncMergeService merge;

    NovelApplyService(MemberNovelRepository novels, CatalogLinkRepository links, SyncMergeService merge) {
        this.novels = novels;
        this.links = links;
        this.merge = merge;
    }

    /**
     * Applies the novels pushed, a novel sent twice in the order of the batch.
     *
     * @return the novels as the server holds them now, by address, and those refused for the quota
     */
    public AppliedNovels apply(Scope scope, List<SyncNovelPush> pushes) {
        Map<SyncNovelId, MemberNovelProjection> stored = novels.findByKeys(scope.userId(), keysOf(pushes)).stream()
                .collect(Collectors.toMap(MemberNovelProjection::key, Function.identity()));
        Set<SyncNovelId> refused = overQuota(scope.userId(), pushes, stored);
        Map<SyncNovelId, EditionLink> editions = links.editionsAt(keysOf(pushes).stream()
                .filter(key -> !refused.contains(key) && editionOf(stored.get(key)) == null).toList());
        Map<SyncNovelId, MemberNovelProjection> held = new LinkedHashMap<>(stored);
        Map<SyncNovelId, MemberNovelProjection> written = new LinkedHashMap<>();

        for (SyncNovelPush push : pushes) {
            SyncNovelId key = new SyncNovelId(push.source(), push.url());

            if (!refused.contains(key)) {
                MemberNovelProjection before = held.getOrDefault(key, MemberNovelProjection.fresh(key,
                        push.snapshot()));
                MemberNovelProjection after = merged(scope, before, push, editions.get(key));

                if (!after.equals(before) || !before.stored()) {
                    held.put(key, after);
                    written.put(key, after);
                }
            }
        }

        Map<SyncNovelId, Long> ids = novels.upsert(scope.userId(), List.copyOf(written.values()));
        written.forEach((key, novel) -> held.put(key, novel.storedAs(Objects.requireNonNull(ids.get(key)))));

        return new AppliedNovels(held, refused);
    }

    private MemberNovelProjection merged(
            Scope scope, MemberNovelProjection before, SyncNovelPush push, @Nullable EditionLink edition) {
        RowMerge row = merge.row(scope, before.authors());
        SyncFavorite favorite = row.favorite(before.favorite(), push.favorite());
        SyncText notes = row.winner(SyncGroup.NOTES, before.notes(), push.notes(), SyncText::at);
        SyncNumber flags = row.winner(SyncGroup.CHAPTER_FLAGS, before.chapterFlags(), push.chapterFlags(),
                SyncNumber::at);
        SyncMove movedTo = row.winner(SyncGroup.MOVED_TO, before.movedTo(), push.movedTo(), SyncMove::at);
        SyncCover cover = row.winner(SyncGroup.CUSTOM_COVER, before.customCover(), push.customCover(),
                SyncCover::at);
        MemberNovelProjection after = new MemberNovelProjection(before.id(), before.key(),
                withCoverHeld(push.snapshot(), before.snapshot()), favorite, notes, flags, movedTo, cover,
                edition == null ? before.editionId() : Long.valueOf(edition.editionId()),
                edition == null ? before.workId() : Long.valueOf(edition.workId()), row.authors(), before.seq());

        return after.sameGroupsAs(before) && before.stored() ? after : after.changed(scope.nextSeq());
    }

    /** The snapshot pushed, with the cover held when it names none: one the check left out never erases it. */
    private static SyncSnapshot withCoverHeld(SyncSnapshot pushed, SyncSnapshot held) {
        return pushed.cover() == null
                ? new SyncSnapshot(pushed.title(), pushed.author(), held.cover(), pushed.status())
                : pushed;
    }

    /** The new novels of the batch past the member's quota, in the order of the batch. */
    private Set<SyncNovelId> overQuota(
            long userId, List<SyncNovelPush> pushes, Map<SyncNovelId, MemberNovelProjection> stored) {
        List<SyncNovelId> fresh = keysOf(pushes).stream().filter(key -> !stored.containsKey(key)).toList();

        if (fresh.isEmpty()) {
            return Set.of();
        }

        long room = Math.max(0, MAX_NOVELS - novels.countOfMember(userId));

        return fresh.stream().skip(room).collect(Collectors.toUnmodifiableSet());
    }

    private static @Nullable Long editionOf(@Nullable MemberNovelProjection novel) {
        return novel == null ? null : novel.editionId();
    }

    private static List<SyncNovelId> keysOf(List<SyncNovelPush> pushes) {
        return pushes.stream().map(push -> new SyncNovelId(push.source(), push.url())).distinct().toList();
    }

    /**
     * The novels of a member once a batch applied.
     *
     * @param novels  every novel the batch named and the server holds, by address
     * @param refused the new novels refused for the quota, whose chapters were left out too
     */
    public record AppliedNovels(Map<SyncNovelId, MemberNovelProjection> novels, Set<SyncNovelId> refused) {

        public Map<Long, SyncNovelId> keysByRow() {
            Map<Long, SyncNovelId> keys = new HashMap<>();
            novels.forEach((key, novel) -> keys.put(novel.id(), key));

            return keys;
        }

        public List<MemberNovelProjection> all() {
            return new ArrayList<>(novels.values());
        }
    }
}
