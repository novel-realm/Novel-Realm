package com.novelrealm.module.sync.chapter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import com.novelrealm.module.sync.chapter.ChapterFinishRepository.ChapterFinish;
import com.novelrealm.module.sync.chapter.MemberChapterRepository.ChapterKey;
import com.novelrealm.module.sync.chapter.ReadingDayRepository.AddedReading;
import com.novelrealm.module.sync.exchange.SyncNovelId;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFinished;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFlag;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncPosition;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncReading;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncGroup;
import com.novelrealm.module.sync.link.CatalogLinkRepository;
import com.novelrealm.module.sync.link.CatalogLinkRepository.ChapterAddress;
import com.novelrealm.module.sync.link.CatalogLinkRepository.ChapterLink;
import com.novelrealm.module.sync.merge.SyncMergeService;
import com.novelrealm.module.sync.merge.SyncMergeService.RowMerge;
import com.novelrealm.module.sync.merge.SyncMergeService.Scope;
import com.novelrealm.module.sync.novel.MemberNovelProjection;
import com.novelrealm.module.sync.setting.HistoryClearApplyService.AppliedClears;

/**
 * Applies the chapters of a batch: each group the latest change wins, a reading stamped before a clear of the
 * history that covers it is cleared, and the reading time a batch adds is added once, whatever wins. The chapter of
 * the catalogue at the chapter's address is cached on its row once the catalogue holds it. Every finish of a chapter is
 * kept, those of a change that lost included, since each is a reading the member did, and the time a batch adds is kept
 * by day too. A member holds at most {@value #MAX_CHAPTERS} chapters: a new one past it is refused until the member's
 * chapters shrink.
 */
@Service
public class ChapterApplyService {

    static final int MAX_CHAPTERS = 1_000_000;

    private final MemberChapterRepository chapters;
    private final ChapterFinishRepository finishes;
    private final ReadingDayRepository days;
    private final CatalogLinkRepository links;
    private final SyncMergeService merge;

    ChapterApplyService(MemberChapterRepository chapters, ChapterFinishRepository finishes,
            ReadingDayRepository days, CatalogLinkRepository links, SyncMergeService merge) {
        this.chapters = chapters;
        this.finishes = finishes;
        this.days = days;
        this.links = links;
        this.merge = merge;
    }

    /**
     * Applies the chapters of the novels pushed that the server holds.
     *
     * @param novels the novels of the batch as the server holds them now, by address
     * @return the new chapters refused for the quota
     */
    public Set<ChapterKey> apply(
            Scope scope, List<SyncNovelPush> pushes, Map<SyncNovelId, MemberNovelProjection> novels,
            AppliedClears clears) {
        List<Pushed> pushed = pushedOf(pushes, novels);
        Map<ChapterKey, MemberChapterProjection> stored = chapters.findByKeys(keysOf(pushed)).stream()
                .collect(Collectors.toMap(row -> new ChapterKey(row.novelRowId(), row.url()), Function.identity()));
        Set<ChapterKey> refused = overQuota(scope.userId(), pushed, stored);
        Map<ChapterAddress, ChapterLink> catalogue = links.chaptersAt(pushed.stream()
                .filter(chapter -> !refused.contains(chapter.key()) && !linked(stored.get(chapter.key())))
                .filter(chapter -> chapter.novel().editionId() != null)
                .map(Pushed::address).distinct().toList());
        Map<ChapterKey, MemberChapterProjection> written = new LinkedHashMap<>();

        for (Pushed chapter : pushed) {
            if (!refused.contains(chapter.key())) {
                MemberChapterProjection before = written.getOrDefault(chapter.key(), stored.getOrDefault(
                        chapter.key(), MemberChapterProjection.fresh(chapter.key().novelRowId(), chapter.push().url(),
                                chapter.push().name(), chapter.push().number())));
                MemberChapterProjection after = merged(scope, before, chapter, catalogue,
                        clears.clearedAt(chapter.novel().key()));

                if (!after.equals(before) || !before.stored()) {
                    written.put(chapter.key(), after);
                }
            }
        }

        chapters.upsert(scope.userId(), List.copyOf(written.values()));
        keepReadings(pushed.stream().filter(chapter -> !refused.contains(chapter.key())).toList());

        return refused;
    }

    /** Keeps what the member read, whichever change of each chapter won. */
    private void keepReadings(List<Pushed> read) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        finishes.add(read.stream().flatMap(chapter -> chapter.push().allFinishes().stream()
                .map(finishedAt -> new ChapterFinish(chapter.key(), finishedAt))).toList());
        days.add(read.stream().filter(chapter -> chapter.push().durationAdd() > 0)
                .map(chapter -> new AddedReading(chapter.novel().id(), dayOf(chapter.push().history(), today),
                        chapter.push().durationAdd()))
                .toList());
    }

    /** The day of a reading, {@code today} when it is unknown or when the clock of the device runs ahead. */
    private static LocalDate dayOf(@Nullable SyncReading reading, LocalDate today) {
        if (reading == null || reading.readAt() == null) {
            return today;
        }

        LocalDate day = LocalDate.ofInstant(Instant.ofEpochMilli(reading.readAt()), ZoneOffset.UTC);

        return day.isAfter(today) ? today : day;
    }

    private MemberChapterProjection merged(Scope scope, MemberChapterProjection before, Pushed chapter,
            Map<ChapterAddress, ChapterLink> catalogue, long clearedAt) {
        SyncChapterPush push = chapter.push();
        RowMerge row = merge.row(scope, before.authors());
        ChapterLink link = chapter.novel().editionId() == null ? null : catalogue.get(chapter.address());
        SyncFlag read = row.winner(SyncGroup.READ, before.read(), push.read(), SyncFlag::at);
        SyncFlag bookmark = row.winner(SyncGroup.BOOKMARK, before.bookmark(), push.bookmark(), SyncFlag::at);
        SyncFinished finished = row.winner(SyncGroup.FINISHED, before.finished(), push.finished(), SyncFinished::at);
        SyncPosition position = row.winner(SyncGroup.POSITION, before.position(), push.position(),
                SyncPosition::at);
        SyncReading history = row.reading(before.history(), push.history(), clearedAt);
        MemberChapterProjection after = new MemberChapterProjection(before.id(), before.novelRowId(), push.url(),
                push.name(), push.number(), read, bookmark, finished, position, history,
                before.durationTotal() + push.durationAdd(),
                link == null ? before.chapterId() : Long.valueOf(link.chapterId()),
                link == null ? before.ordinal() : Integer.valueOf(link.ordinal()), row.authors(), before.seq());

        if (after.sameMarksAs(before) && before.stored() && after.durationTotal() == before.durationTotal()) {
            return after;
        }

        return after.changed(scope.nextSeq());
    }

    /** The new chapters of the batch past the member's quota, in the order of the batch. */
    private Set<ChapterKey> overQuota(
            long userId, List<Pushed> pushed, Map<ChapterKey, MemberChapterProjection> stored) {
        List<ChapterKey> fresh = keysOf(pushed).stream().filter(key -> !stored.containsKey(key)).toList();

        if (fresh.isEmpty()) {
            return Set.of();
        }

        long room = Math.max(0, MAX_CHAPTERS - chapters.countOfMember(userId));

        return fresh.stream().skip(room).collect(Collectors.toUnmodifiableSet());
    }

    private static boolean linked(@Nullable MemberChapterProjection chapter) {
        return chapter != null && chapter.chapterId() != null;
    }

    private static List<Pushed> pushedOf(
            List<SyncNovelPush> pushes, Map<SyncNovelId, MemberNovelProjection> novels) {
        List<Pushed> pushed = new ArrayList<>();

        for (SyncNovelPush novelPush : pushes) {
            MemberNovelProjection novel = novels.get(new SyncNovelId(novelPush.source(), novelPush.url()));

            if (novel != null) {
                novelPush.chapters().forEach(push -> pushed.add(new Pushed(novel, push)));
            }
        }

        return pushed;
    }

    private static List<ChapterKey> keysOf(List<Pushed> pushed) {
        return pushed.stream().map(Pushed::key).distinct().toList();
    }

    /** A chapter pushed, with the novel the server holds it under. */
    private record Pushed(MemberNovelProjection novel, SyncChapterPush push) {

        ChapterKey key() {
            return new ChapterKey(novel.id(), push.url());
        }

        ChapterAddress address() {
            return new ChapterAddress(novel.editionId() == null ? 0 : novel.editionId(), push.url());
        }
    }
}
