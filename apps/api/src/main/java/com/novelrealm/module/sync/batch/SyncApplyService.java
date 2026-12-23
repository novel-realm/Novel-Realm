package com.novelrealm.module.sync.batch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.novelrealm.module.sync.category.CategoryApplyService;
import com.novelrealm.module.sync.category.CategoryApplyService.AppliedCategories;
import com.novelrealm.module.sync.category.MembershipApplyService;
import com.novelrealm.module.sync.chapter.ChapterApplyService;
import com.novelrealm.module.sync.chapter.MemberChapterRepository;
import com.novelrealm.module.sync.chapter.MemberChapterRepository.ChapterKey;
import com.novelrealm.module.sync.exchange.SyncNovelId;
import com.novelrealm.module.sync.exchange.SyncRequest;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMembership;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.merge.SyncMergeService.Scope;
import com.novelrealm.module.sync.novel.MemberNovelProjection;
import com.novelrealm.module.sync.novel.NovelApplyService;
import com.novelrealm.module.sync.novel.NovelApplyService.AppliedNovels;
import com.novelrealm.module.sync.setting.HistoryClearApplyService;
import com.novelrealm.module.sync.setting.HistoryClearApplyService.AppliedClears;
import com.novelrealm.module.sync.setting.PreferenceApplyService;
import com.novelrealm.module.sync.validation.SyncFindingsResponse;
import com.novelrealm.module.sync.validation.SyncFindingsResponse.Named;
import com.novelrealm.module.sync.validation.SyncValidator.Validation;

/**
 * Applies a checked batch, kind by kind, with a few statements per kind whatever the number of its rows. The
 * categories come first, so that a membership finds the category another device has not sent yet, as a placeholder
 * its own batch fills; the clears of the history come before the chapters, so that a reading older than a clear is
 * dropped even when it arrives after it.
 */
@Service
class SyncApplyService {

    private final CategoryApplyService categories;
    private final MembershipApplyService memberships;
    private final HistoryClearApplyService clears;
    private final NovelApplyService novels;
    private final ChapterApplyService chapters;
    private final MemberChapterRepository chapterRows;
    private final PreferenceApplyService preferences;

    SyncApplyService(CategoryApplyService categories, MembershipApplyService memberships,
            HistoryClearApplyService clears, NovelApplyService novels, ChapterApplyService chapters,
            MemberChapterRepository chapterRows, PreferenceApplyService preferences) {
        this.categories = categories;
        this.memberships = memberships;
        this.clears = clears;
        this.novels = novels;
        this.chapters = chapters;
        this.chapterRows = chapterRows;
        this.preferences = preferences;
    }

    /**
     * Applies the batch, and adds to its findings the new rows the member's quotas refused. A novel whose clear of the
     * history or one of whose categories a quota refused is refused whole, its chapters and memberships with it, as its
     * device takes the refusal of any part of a novel.
     */
    void apply(Scope scope, Validation validation, long serverNow) {
        SyncRequest batch = validation.batch();
        SyncFindingsResponse findings = validation.findings();
        AppliedCategories named = categories.apply(scope, batch.categories(), namedByMemberships(batch));
        named.refused().forEach(uuid -> findings.refuseOverQuota(Named.category(uuid)));
        AppliedClears cleared = clears.apply(scope, batch.historyClears(),
                batch.novels().stream().map(SyncApplyService::keyOf).toList());
        refuseClears(batch.novels(), cleared.refused(), findings);
        refuseMembershipsOfRefused(batch.novels(), named.refused(), findings);
        Set<SyncNovelId> refusedWhole = new HashSet<>(cleared.refused());
        refusedWhole.addAll(namingAny(batch.novels(), named.refused()));
        List<SyncNovelPush> pushes = batch.novels().stream()
                .filter(push -> !refusedWhole.contains(keyOf(push))).toList();
        AppliedNovels held = novels.apply(scope, pushes);
        held.refused().forEach(key -> findings.refuseOverQuota(Named.novel(key)));

        memberships.apply(scope, membershipsByRow(pushes, held), named.named());
        Set<ChapterKey> refused = chapters.apply(scope, pushes, held.novels(), cleared);
        Map<Long, SyncNovelId> keys = held.keysByRow();
        refused.forEach(key -> findings.refuseOverQuota(
                Named.chapter(Objects.requireNonNull(keys.get(key.novelRowId())), key.url())));
        chapterRows.clearReadings(scope, cleared.raised());

        if (CategoryApplyService.namesAny(batch.categories())) {
            categories.mergeSameNames(scope, serverNow);
        }

        preferences.apply(scope, batch.preferences());
    }

    /** The clears refused for the quota, and with each the novel of the batch it covers. */
    static void refuseClears(List<SyncNovelPush> pushes, Set<SyncNovelId> refused, SyncFindingsResponse findings) {
        refused.forEach(novel -> findings.refuseOverQuota(Named.historyClear(novel)));

        pushes.stream().map(SyncApplyService::keyOf).filter(refused::contains).distinct()
                .forEach(novel -> findings.refuseOverQuota(Named.novel(novel)));
    }

    /** A membership in a category refused for the quota is refused with it, so that its device sends it again. */
    static void refuseMembershipsOfRefused(
            List<SyncNovelPush> pushes, Set<UUID> refused, SyncFindingsResponse findings) {
        if (refused.isEmpty()) {
            return;
        }

        pushes.forEach(push -> push.categories().stream().filter(membership -> refused.contains(membership.uuid()))
                .forEach(membership -> findings.refuseOverQuota(Named.membership(keyOf(push), membership.uuid()))));
    }

    /** The novels with a membership in one of these categories. */
    static Set<SyncNovelId> namingAny(List<SyncNovelPush> pushes, Set<UUID> categories) {
        return pushes.stream()
                .filter(push -> push.categories().stream().anyMatch(membership -> categories.contains(
                        membership.uuid())))
                .map(SyncApplyService::keyOf).collect(Collectors.toSet());
    }

    static SyncNovelId keyOf(SyncNovelPush push) {
        return new SyncNovelId(push.source(), push.url());
    }

    private static Set<UUID> namedByMemberships(SyncRequest batch) {
        Set<UUID> named = new HashSet<>();
        batch.novels().forEach(novel -> novel.categories().forEach(membership -> named.add(membership.uuid())));

        return named;
    }

    private static Map<Long, List<SyncMembership>> membershipsByRow(List<SyncNovelPush> pushes, AppliedNovels held) {
        Map<Long, List<SyncMembership>> byRow = new LinkedHashMap<>();

        for (SyncNovelPush push : pushes) {
            MemberNovelProjection novel = held.novels().get(keyOf(push));

            if (novel != null && !push.categories().isEmpty()) {
                byRow.computeIfAbsent(novel.id(), row -> new ArrayList<>()).addAll(push.categories());
            }
        }

        return byRow;
    }
}
