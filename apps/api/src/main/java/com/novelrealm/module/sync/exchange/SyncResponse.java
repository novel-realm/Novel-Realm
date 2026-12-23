package com.novelrealm.module.sync.exchange;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.sync.exchange.SyncRequest.SyncCover;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFavorite;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFinished;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFlag;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMembership;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMove;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNumber;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncPosition;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncPreference;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncReading;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncSnapshot;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;

/**
 * The answer to a batch. It carries the echo, the state the server resolved of every entry the batch named, which the
 * device takes for the rows it has not changed since, whatever their stamps; and a pull page, the rows the other
 * devices changed past the cursor, the batch's own excluded. A first pull sends the categories, then the novels without
 * their chapters, then the chapters. The values travel in the groups of {@link SyncRequest}, a group never set left
 * out as null.
 *
 * @param appliedBatch   the batch the server applied, or had applied when the request went again
 * @param serverTime     the server's clock when it answered, in epoch milliseconds, which bounds the device's clock
 * @param cursor         where the next pull starts
 * @param more           whether rows remain past this page
 * @param reset          whether the server lost the batches it acknowledged to this device, as a restore does: nothing
 *                       was applied, and the device pulls from the start, then sends every row it holds again
 * @param clamped        the groups whose stamp, too far in the future, the server lowered to its own clock
 * @param merges         the works an administrator merged past the cursor
 * @param categoryMerges the categories of the same name merged into the oldest of them
 * @param rejected       the entries the server refused, each alone
 */
public record SyncResponse(
        UUID appliedBatch, long serverTime, String cursor, boolean more, boolean reset, List<SyncNovelPull> novels,
        List<SyncCategoryPull> categories, List<SyncHistoryClear> historyClears, List<SyncPreference> preferences,
        List<SyncClamped> clamped, List<SyncWorkMerge> merges, List<SyncCategoryMerge> categoryMerges,
        List<SyncRejection> rejected) {

    /**
     * A novel as the server holds it for the member.
     *
     * @param link the work and the edition of the catalogue at this address, null while the catalogue lacks it
     */
    public record SyncNovelPull(
            String source, String url, SyncSnapshot snapshot, @Nullable SyncFavorite favorite,
            @Nullable SyncText notes, @Nullable SyncNumber chapterFlags, @Nullable SyncMove movedTo,
            @Nullable SyncCover customCover, List<SyncMembership> categories, List<SyncChapterPull> chapters,
            @Nullable SyncNovelLink link) {}

    /**
     * A chapter as the server holds it for the member.
     *
     * @param durationTotal the member's reading time of the chapter on every device, in milliseconds
     * @param link          the chapter of the catalogue at this address, null while the catalogue lacks it
     */
    public record SyncChapterPull(
            String url, String name, double number, @Nullable SyncFlag read, @Nullable SyncFlag bookmark,
            @Nullable SyncFinished finished, @Nullable SyncPosition position, @Nullable SyncReading history,
            long durationTotal, @Nullable SyncChapterLink link) {}

    /**
     * A category as the server holds it for the member.
     *
     * @param serverId its id on the server, which a shared shelf names
     */
    public record SyncCategoryPull(
            UUID uuid, @Nullable SyncText name, @Nullable SyncNumber order, @Nullable SyncNumber flags,
            @Nullable Long deletedAt, long serverId) {}

    /** The ids of the catalogue a novel's comments, posts and reviews use. */
    public record SyncNovelLink(long novelId, long editionId) {}

    /**
     * The id of the catalogue a chapter's comments and passages use.
     *
     * @param ordinal its place in the edition, which the server gives and the spoiler gate compares
     */
    public record SyncChapterLink(long chapterId, int ordinal) {}

    /**
     * A group whose stamp the server lowered to its clock. The fields that name the entry are those of its kind: the
     * novel, its chapter, the category, the category of a membership, the setting, or the novel of a clear of the
     * History, none for a clear of the whole History.
     *
     * @param chapterUrl    the chapter, for the groups of a chapter
     * @param categoryUuid  the category, for the groups of a category and a membership
     * @param preferenceKey the setting, for a preference
     */
    public record SyncClamped(
            SyncGroup group, @Nullable String source, @Nullable String url, @Nullable String chapterUrl,
            @Nullable UUID categoryUuid, @Nullable String preferenceKey) {}

    /** A work an administrator merged into another: the device moves the ids it holds of {@code absorbed}. */
    public record SyncWorkMerge(long absorbed, long kept) {}

    /** Two categories of the same name, created on two devices, merged into the older one. */
    public record SyncCategoryMerge(UUID absorbed, UUID kept) {}

    /**
     * An entry the server refused, named as in {@link SyncClamped}.
     *
     * @param message   the reason, in the language of the request
     * @param retryable whether it may apply later, as a quota freed: the device sends it again, as any refused entry,
     *                  when the row changes or when the member asks for a sync
     */
    public record SyncRejection(
            SyncEntity entity, @Nullable String source, @Nullable String url, @Nullable String chapterUrl,
            @Nullable UUID categoryUuid, @Nullable String preferenceKey, SyncRejectionKind reason, String message,
            boolean retryable) {}

    /** The groups of values a stamp orders. */
    public enum SyncGroup {
        FAVORITE, NOTES, CHAPTER_FLAGS, MOVED_TO, CUSTOM_COVER, MEMBERSHIP, READ, BOOKMARK, FINISHED, POSITION, HISTORY,
        CATEGORY_NAME, CATEGORY_ORDER, CATEGORY_FLAGS, CATEGORY_DELETED, HISTORY_CLEAR, PREFERENCE
    }

    /** The kinds of rows a batch sends; a clear of the history is named by the novel it covers. */
    public enum SyncEntity { NOVEL, CHAPTER, CATEGORY, PREFERENCE, HISTORY_CLEAR }
}
