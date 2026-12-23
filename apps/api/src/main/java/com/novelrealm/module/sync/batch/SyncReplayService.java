package com.novelrealm.module.sync.batch;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.novelrealm.module.sync.category.MemberCategoryProjection;
import com.novelrealm.module.sync.category.MemberCategoryRepository;
import com.novelrealm.module.sync.chapter.MemberChapterRepository;
import com.novelrealm.module.sync.chapter.MemberChapterRepository.ChapterKey;
import com.novelrealm.module.sync.exchange.SyncNovelId;
import com.novelrealm.module.sync.exchange.SyncRequest;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.novel.MemberNovelProjection;
import com.novelrealm.module.sync.novel.MemberNovelRepository;
import com.novelrealm.module.sync.setting.HistoryClearApplyService;
import com.novelrealm.module.sync.setting.HistoryClearProjection;
import com.novelrealm.module.sync.setting.HistoryClearRepository;
import com.novelrealm.module.sync.validation.SyncFindingsResponse;
import com.novelrealm.module.sync.validation.SyncFindingsResponse.Named;

/**
 * The refusals of the quotas a batch sent again gets once more, without applying it again: the batch applied the
 * first time, and its answer, which carried them, was lost. A quota refuses only rows the server does not hold, and
 * the server deletes none of them but the clears a later clear of the whole history covers, so every new row the batch
 * names that the server does not hold now was refused then. Without them, the device would take the rows as applied
 * and never send them again.
 */
@Service
class SyncReplayService {

    private static final SyncNovelId EVERYTHING = new SyncNovelId("", "");

    private final MemberCategoryRepository categories;
    private final HistoryClearRepository clears;
    private final MemberNovelRepository novels;
    private final MemberChapterRepository chapters;

    SyncReplayService(MemberCategoryRepository categories, HistoryClearRepository clears,
            MemberNovelRepository novels, MemberChapterRepository chapters) {
        this.categories = categories;
        this.clears = clears;
        this.novels = novels;
        this.chapters = chapters;
    }

    /** Adds to the findings of a batch the server applied already the refusals its quotas gave it then. */
    void refuseAgain(long userId, SyncRequest batch, SyncFindingsResponse findings) {
        Set<UUID> refusedCategories = unheldCategories(userId, batch);
        refusedCategories.forEach(uuid -> findings.refuseOverQuota(Named.category(uuid)));
        SyncApplyService.refuseMembershipsOfRefused(batch.novels(), refusedCategories, findings);
        Set<SyncNovelId> refusedClears = unheldClears(userId, batch.historyClears());
        SyncApplyService.refuseClears(batch.novels(), refusedClears, findings);
        Set<SyncNovelId> refusedWhole = new HashSet<>(refusedClears);
        refusedWhole.addAll(SyncApplyService.namingAny(batch.novels(), refusedCategories));
        List<SyncNovelPush> pushes = batch.novels().stream()
                .filter(push -> !refusedWhole.contains(SyncApplyService.keyOf(push))).toList();
        Map<SyncNovelId, MemberNovelProjection> held = novels.findByKeys(userId, pushes.stream()
                .map(SyncApplyService::keyOf).distinct().toList()).stream()
                .collect(Collectors.toMap(MemberNovelProjection::key, novel -> novel));

        pushes.stream().map(SyncApplyService::keyOf).distinct().filter(key -> !held.containsKey(key))
                .forEach(key -> findings.refuseOverQuota(Named.novel(key)));
        unheldChapters(pushes, held).forEach(chapter -> findings.refuseOverQuota(chapter));
    }

    /** The categories the batch names, its memberships included, that the server does not hold. */
    private Set<UUID> unheldCategories(long userId, SyncRequest batch) {
        Set<UUID> named = new LinkedHashSet<>();
        batch.categories().forEach(category -> named.add(category.uuid()));
        batch.novels().forEach(novel -> novel.categories().forEach(membership -> named.add(membership.uuid())));
        categories.findByUuids(userId, named).stream().map(MemberCategoryProjection::uuid).forEach(named::remove);

        return named;
    }

    /** The clears of one novel the server does not hold, nor a clear of the whole history as late. */
    private Set<SyncNovelId> unheldClears(long userId, List<SyncHistoryClear> pushes) {
        Set<SyncNovelId> scopes = new HashSet<>();
        pushes.forEach(push -> scopes.add(HistoryClearApplyService.keyOf(push.scope())));
        scopes.add(EVERYTHING);
        Map<SyncNovelId, Long> held = new HashMap<>();
        clears.findOfScopes(userId, scopes).forEach(clear -> held.put(keyOf(clear), clear.at()));
        long everything = held.getOrDefault(EVERYTHING, 0L);

        return pushes.stream().filter(push -> push.at() > everything)
                .map(push -> HistoryClearApplyService.keyOf(push.scope()))
                .filter(key -> !key.equals(EVERYTHING) && !held.containsKey(key))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** The chapters of the novels the server holds that it does not hold. */
    private List<Named> unheldChapters(List<SyncNovelPush> pushes, Map<SyncNovelId, MemberNovelProjection> held) {
        Map<ChapterKey, SyncNovelId> named = new HashMap<>();

        for (SyncNovelPush push : pushes) {
            MemberNovelProjection novel = held.get(SyncApplyService.keyOf(push));

            if (novel != null) {
                push.chapters().forEach(chapter -> named.put(new ChapterKey(novel.id(), chapter.url()),
                        novel.key()));
            }
        }

        Set<ChapterKey> stored = chapters.findByKeys(named.keySet()).stream()
                .map(chapter -> new ChapterKey(chapter.novelRowId(), chapter.url())).collect(Collectors.toSet());

        return named.entrySet().stream().filter(entry -> !stored.contains(entry.getKey()))
                .map(entry -> Named.chapter(entry.getValue(), entry.getKey().url())).toList();
    }

    private static SyncNovelId keyOf(HistoryClearProjection clear) {
        return new SyncNovelId(clear.source(), clear.address());
    }
}
