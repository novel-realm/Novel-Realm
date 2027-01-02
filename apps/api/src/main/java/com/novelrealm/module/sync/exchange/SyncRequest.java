package com.novelrealm.module.sync.exchange;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.jspecify.annotations.Nullable;

/**
 * A batch of the sync: what the device changed since the last batch the server acknowledged, and where its last pull
 * stopped. Even a pure pull carries a fresh {@code batchId}. Every value a member sets travels in a group with the
 * stamp of its last change, {@code at}, a hybrid logical clock in epoch milliseconds that the latest change wins by; a
 * group the member never set, stamped 0, is left out, as null. A text the server stores in a bounded column, such as a
 * title, is cut to it rather than refused; an entry the server cannot take is refused alone, in the answer's
 * {@code rejected}, and the rest of the batch applies.
 *
 * @param accountId   the account the device built the batch for: another than the signed-in one is refused whole
 * @param deviceId    the device, one per database file
 * @param batchId     fresh for every request, the same when a request goes again after its answer was lost
 * @param lastBatchId the last batch the server acknowledged to this device, null before the first
 * @param cursor      where the last pull stopped, as the server gave it; null to pull everything from the start
 * @param clock       the device's clock when it sent the batch, in epoch milliseconds
 */
public record SyncRequest(
        @Positive long accountId,
        @NotNull UUID deviceId,
        @NotNull UUID batchId,
        @Nullable UUID lastBatchId,
        @Nullable @Size(max = CURSOR_LENGTH) String cursor,
        long clock,
        @NotNull @Size(max = MAX_NOVELS) List<@NotNull @Valid SyncNovelPush> novels,
        @NotNull @Size(max = MAX_CATEGORIES) List<@NotNull @Valid SyncCategoryPush> categories,
        @NotNull @Size(max = MAX_HISTORY_CLEARS) List<@NotNull @Valid SyncHistoryClear> historyClears,
        @NotNull @Size(max = MAX_PREFERENCES) List<@NotNull @Valid SyncPreference> preferences) {

    /** The novels one batch sends at most; the device splits a larger push. */
    public static final int MAX_NOVELS = 200;

    /** The chapters one batch sends at most, all its novels together. */
    public static final int MAX_CHAPTERS = 5_000;

    static final int MAX_CATEGORIES = 1_000;
    static final int MAX_HISTORY_CLEARS = 1_000;
    static final int MAX_PREFERENCES = 200;

    /** The finishes one batch sends of one chapter at most, far above what a member reads of it between two syncs. */
    static final int MAX_FINISHES = 1_000;
    static final int CURSOR_LENGTH = 200;

    /** The chapters of the batch, all its novels together. */
    public int chapterCount() {
        return novels.stream().mapToInt(novel -> novel.chapters().size()).sum();
    }

    /**
     * A novel the device changed, with only its chapters that changed.
     *
     * @param source       the family key of its source, such as {@code archiveofourown} for every language variant, or
     *                     the fixed name of a source of a repository, such as {@code lnreader:royalroad}
     * @param url          its address at the source: relative to its site, as the server's validator writes it, or as
     *                     the extension of the repository gives it
     * @param snapshot     what the device shows of it, so that another device or a shared shelf can show it before its
     *                     source answers
     * @param categories   its memberships the member changed, a removal included
     * @param customCover  the hash of the cover the member chose, whose image travels by {@code /api/sync/covers}
     */
    public record SyncNovelPush(
            @NotBlank String source,
            @NotBlank String url,
            @NotNull @Valid SyncSnapshot snapshot,
            @Nullable @Valid SyncFavorite favorite,
            @Nullable @Valid SyncText notes,
            @Nullable @Valid SyncNumber chapterFlags,
            @Nullable @Valid SyncMove movedTo,
            @Nullable @Valid SyncCover customCover,
            @NotNull List<@NotNull @Valid SyncMembership> categories,
            @NotNull @Size(max = MAX_CHAPTERS) List<@NotNull @Valid SyncChapterPush> chapters) {}

    /**
     * A chapter the device changed.
     *
     * @param url         its address at the source, written as that of its novel: its key within the novel
     * @param name        its title at the source, empty when it has none
     * @param number      the number the device recognized, -1 when it found none
     * @param durationAdd the reading time, in milliseconds, the device added since its last batch; added once per
     *                    batch. A negative one, which a clock set back while reading gives, adds nothing
     * @param finishes    every time the reader finished the chapter that the device does not know the server holds, in
     *                    epoch milliseconds, null when there is none: {@code finished} tells the last one alone, and
     *                    each is a reading of its own for the calendar. The first finish of a chapter read before it
     *                    comes with the time of that earlier reading. One sent twice counts once
     */
    public record SyncChapterPush(
            @NotBlank String url,
            @NotNull String name,
            double number,
            @Nullable @Valid SyncFlag read,
            @Nullable @Valid SyncFlag bookmark,
            @Nullable @Valid SyncFinished finished,
            @Nullable @Valid SyncPosition position,
            @Nullable @Valid SyncReading history,
            long durationAdd,
            @Nullable @Size(max = MAX_FINISHES) List<@NotNull Long> finishes) {

        /** The times the reader finished the chapter that this push tells, the last one included. */
        public Set<Long> allFinishes() {
            Set<Long> all = new LinkedHashSet<>(finishes == null ? List.of() : finishes);

            if (finished != null && finished.value() != null) {
                all.add(finished.value());
            }

            return all;
        }
    }

    /**
     * A category the device changed. Its uuid is its identity on every device; a deletion is final.
     *
     * @param order     its place among the categories; two equal places sort by uuid
     * @param flags     its sort and display, as Mihon's flags
     * @param deletedAt when the member deleted it, in epoch milliseconds, null while it is alive
     */
    public record SyncCategoryPush(
            @NotNull UUID uuid,
            @Nullable @Valid SyncText name,
            @Nullable @Valid SyncNumber order,
            @Nullable @Valid SyncNumber flags,
            @Nullable Long deletedAt) {}

    /**
     * What a device shows of a novel. It creates the novel on another device and fills a shared shelf, and never
     * overwrites what a device read at the source.
     *
     * @param cover  the address of the cover at the source, kept only on a host of the source, or in https for a source
     *               of a repository
     * @param status Mihon's status of the novel at its source, null when unknown
     */
    public record SyncSnapshot(
            @NotNull String title, @Nullable String author, @Nullable String cover, @Nullable Integer status) {}

    /**
     * Whether the novel is in the library.
     *
     * @param addedAt when it entered the library, in epoch milliseconds, null once it left it
     */
    public record SyncFavorite(@Nullable Long addedAt, long at) {}

    /** A text the member wrote, such as the notes of a novel or the name of a category. */
    public record SyncText(@NotNull String value, long at) {}

    /** A number the member set, such as the chapter settings of a novel or the place of a category. */
    public record SyncNumber(long value, long at) {}

    /** A boolean the member set, such as the read or bookmark mark of a chapter. */
    public record SyncFlag(boolean value, long at) {}

    /**
     * The novel the member migrated this one to; marks made on this one after {@code at} follow to it.
     *
     * @param source the target's source, named as that of a novel, null once the record is cleared
     * @param url    the target's address at its source, null once the record is cleared
     */
    public record SyncMove(@Nullable String source, @Nullable String url, long at) {}

    /**
     * The cover the member chose for a novel.
     *
     * @param sha256 the SHA-256 of its image in lowercase hexadecimal, null once the member removed it
     */
    public record SyncCover(@Nullable String sha256, long at) {}

    /**
     * Whether a novel is filed under a category, its removal included.
     *
     * @param uuid the category, which a membership may name before the category itself arrives
     */
    public record SyncMembership(@NotNull UUID uuid, boolean member, long at) {}

    /**
     * When the reader last finished the chapter.
     *
     * @param value in epoch milliseconds, null while it is not finished
     */
    public record SyncFinished(@Nullable Long value, long at) {}

    /**
     * Where the reader stands in a chapter.
     *
     * @param block  the index of the paragraph at the top of the screen
     * @param offset the share of that paragraph scrolled past, from 0 to 9,999
     */
    public record SyncPosition(int block, int offset, long at) {}

    /**
     * When the chapter was last read, which places it in the History.
     *
     * @param readAt in epoch milliseconds, null once the member removed it from the History
     */
    public record SyncReading(@Nullable Long readAt, long at) {}

    /**
     * A clear of the History: every reading stamped before it is removed, those another device sends late included.
     *
     * @param scope {@code *} for the whole History, or the source and the address of one novel as
     *              {@code <source>|<url>}: the first bar ends the source, and the address may hold others
     */
    public record SyncHistoryClear(@NotBlank String scope, long at) {}

    /**
     * A setting that follows the member between devices.
     *
     * @param key   its name, the same on every device
     * @param value its value as JSON text, such as {@code 18}, {@code true} or {@code "dark"}
     */
    public record SyncPreference(@NotBlank String key, @NotNull String value, long at) {}
}
