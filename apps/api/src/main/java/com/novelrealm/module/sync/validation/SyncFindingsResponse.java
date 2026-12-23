package com.novelrealm.module.sync.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.sync.exchange.SyncNovelId;
import com.novelrealm.module.sync.exchange.SyncRejectionKind;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncClamped;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncEntity;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncGroup;
import com.novelrealm.module.sync.merge.SyncMergeService;

/**
 * What the checks of one batch found, for its answer: the stamps the server lowered to its clock and the entries it
 * refused. A refusal carries no message: the answer writes it in the language of the request.
 */
public final class SyncFindingsResponse {

    private final SyncMergeService merge;
    private final long serverNow;
    private final List<SyncClamped> clamped = new ArrayList<>();
    private final List<Refusal> refusals = new ArrayList<>();

    SyncFindingsResponse(SyncMergeService merge, long serverNow) {
        this.merge = merge;
        this.serverNow = serverNow;
    }

    public List<SyncClamped> clamped() {
        return List.copyOf(clamped);
    }

    public List<Refusal> refusals() {
        return List.copyOf(refusals);
    }

    /** The stamp the server keeps, and the report of the group when it lowered it. */
    long stamp(long at, Named entry, SyncGroup group) {
        long kept = merge.clamped(at, serverNow);

        if (kept != at) {
            clamped.add(new SyncClamped(group, entry.source(), entry.url(), entry.chapterUrl(), entry.categoryUuid(),
                    entry.preferenceKey()));
        }

        return kept;
    }

    void refuse(Named entry, SyncRejectionKind reason) {
        refusals.add(new Refusal(entry, reason, reason == SyncRejectionKind.SYNC_QUOTA_REACHED));
    }

    /** Refuses the new novels and chapters past the member's quota, which a later batch may send again. */
    public void refuseOverQuota(Named entry) {
        refuse(entry, SyncRejectionKind.SYNC_QUOTA_REACHED);
    }

    /**
     * What names an entry of a batch, as {@link SyncClamped} does.
     *
     * @param entity the kind of the entry
     */
    public record Named(
            SyncEntity entity, @Nullable String source, @Nullable String url, @Nullable String chapterUrl,
            @Nullable UUID categoryUuid, @Nullable String preferenceKey) {

        public static Named novel(SyncNovelId novel) {
            return new Named(SyncEntity.NOVEL, novel.source(), novel.url(), null, null, null);
        }

        public static Named chapter(SyncNovelId novel, String chapterUrl) {
            return new Named(SyncEntity.CHAPTER, novel.source(), novel.url(), chapterUrl, null, null);
        }

        public static Named membership(SyncNovelId novel, UUID category) {
            return new Named(SyncEntity.NOVEL, novel.source(), novel.url(), null, category, null);
        }

        public static Named historyClear(SyncNovelId novel) {
            return new Named(SyncEntity.HISTORY_CLEAR, novel.source(), novel.url(), null, null, null);
        }

        static Named wholeHistory() {
            return new Named(SyncEntity.NOVEL, null, null, null, null, null);
        }

        public static Named category(UUID category) {
            return new Named(SyncEntity.CATEGORY, null, null, null, category, null);
        }

        static Named preference(String key) {
            return new Named(SyncEntity.PREFERENCE, null, null, null, null, key);
        }
    }

    /**
     * An entry the server refused.
     *
     * @param retryable whether it may apply later, as the quota frees
     */
    public record Refusal(Named entry, SyncRejectionKind reason, boolean retryable) {}
}
