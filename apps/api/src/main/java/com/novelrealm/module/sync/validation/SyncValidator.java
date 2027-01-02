package com.novelrealm.module.sync.validation;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import com.novelrealm.module.catalog.extension.SiteAddressValidator;
import com.novelrealm.module.catalog.extension.SourceKeyValidator;
import com.novelrealm.module.sync.exchange.SyncNovelId;
import com.novelrealm.module.sync.exchange.SyncRejectionKind;
import com.novelrealm.module.sync.exchange.SyncRequest;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncCover;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFavorite;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFinished;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFlag;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMembership;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMove;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNumber;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncPosition;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncReading;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncSnapshot;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncGroup;
import com.novelrealm.module.sync.merge.SyncMergeService;
import com.novelrealm.module.sync.validation.SyncFindingsResponse.Named;

/**
 * The checks of the novels and chapters of a batch. A source key any site could carry is accepted, known or not, so
 * that the novels of a site the index dropped stay backed up, and so is the fixed name of a source of a repository. An
 * address is taken only as the app stores it, by the rule of {@link SiteAddressValidator}, which the catalogue's sheets
 * apply too, so that one page never has two names.
 */
@Component
public class SyncValidator {

    static final int TITLE_LENGTH = 255;
    static final int AUTHOR_LENGTH = 255;
    static final int CHAPTER_NAME_LENGTH = 255;
    static final int CHAPTER_ADDRESS_BYTES = 2_000;
    static final int NOTES_LENGTH = 10_000;
    static final int LAST_OFFSET = 9_999;

    /** The largest status the column holds, a smallint; Mihon's statuses run from 0 to 6. */
    static final int LAST_STATUS = Short.MAX_VALUE;

    /** The largest number the column holds, a real. */
    static final double LARGEST_NUMBER = Float.MAX_VALUE;
    private static final char REPLACEMENT_CHARACTER = '\uFFFD';
    private static final Pattern SHA_256 = Pattern.compile("[0-9a-f]{64}");

    private final SyncCoverValidator covers;
    private final SyncSettingValidator settings;
    private final SyncMergeService merge;

    SyncValidator(SyncCoverValidator covers, SyncSettingValidator settings, SyncMergeService merge) {
        this.covers = covers;
        this.settings = settings;
        this.merge = merge;
    }

    /** The batch as the server applies it, and what its checks found. */
    public Validation validate(SyncRequest request, long serverNow) {
        SyncFindingsResponse findings = new SyncFindingsResponse(merge, serverNow);
        List<SyncNovelPush> novels = new ArrayList<>();

        for (SyncNovelPush novel : request.novels()) {
            validNovel(novel, findings).ifPresent(novels::add);
        }

        SyncRequest batch = new SyncRequest(request.accountId(), request.deviceId(), request.batchId(),
                request.lastBatchId(), request.cursor(), request.clock(), novels,
                settings.categories(request.categories(), findings),
                settings.historyClears(request.historyClears(), findings),
                settings.preferences(request.preferences(), findings));

        return new Validation(batch, findings, serverNow);
    }

    /**
     * Whether the app would store this address as it is, as the sheets keep it. An address that held a character no
     * text may hold, which the body of the batch replaced, names no page.
     */
    static boolean isNovelAddress(String source, @Nullable String address) {
        return address != null && SiteAddressValidator.isAddressAt(source, address)
                && address.indexOf(REPLACEMENT_CHARACTER) < 0;
    }

    /**
     * The same rule for a chapter, whose address may be longer: a site that writes a title in another script than the
     * Latin one gives nine characters to each of its letters. Only the member's rows hold it, bounded in bytes by the
     * index that finds a chapter by its address; the sheets leave out a chapter past the length of the catalogue.
     */
    static boolean isChapterAddress(String source, @Nullable String address) {
        return address != null && address.getBytes(StandardCharsets.UTF_8).length <= CHAPTER_ADDRESS_BYTES
                && SiteAddressValidator.isAddressOfAnyLengthAt(source, address)
                && address.indexOf(REPLACEMENT_CHARACTER) < 0;
    }

    /**
     * The novel as the server applies it, or nothing when a check refuses it. A refusal covers the whole novel, its
     * chapters and memberships included, as its device takes it: the device keeps every part of it to send again.
     */
    private Optional<SyncNovelPush> validNovel(SyncNovelPush novel, SyncFindingsResponse findings) {
        SyncNovelId key = new SyncNovelId(novel.source(), novel.url());
        SyncRejectionKind refusal = refusalOf(novel);

        if (refusal != null) {
            findings.refuse(Named.novel(key), refusal);

            return Optional.empty();
        }

        return Optional.of(new SyncNovelPush(novel.source(), novel.url(), snapshotOf(novel),
                favoriteOf(novel, findings), notesOf(novel, findings), flagsOf(novel, findings),
                moveOf(novel, findings), coverOf(novel, findings),
                memberships(key, novel.categories(), findings), chapters(key, novel.chapters(), findings)));
    }

    /** Why the novel is refused: a malformed key or address, notes too long, a move to a malformed one. */
    private static @Nullable SyncRejectionKind refusalOf(SyncNovelPush novel) {
        if (!SourceKeyValidator.isSourceKey(novel.source())) {
            return SyncRejectionKind.SYNC_SOURCE_INVALID;
        }

        if (!isNovelAddress(novel.source(), novel.url())) {
            return SyncRejectionKind.SYNC_ADDRESS_INVALID;
        }

        SyncText notes = novel.notes();

        if (notes != null && notes.value().length() > NOTES_LENGTH) {
            return SyncRejectionKind.SYNC_NOTES_TOO_LONG;
        }

        SyncMove move = novel.movedTo();

        if (move == null || (move.source() == null && move.url() == null)) {
            return null;
        }

        String target = move.source();

        if (target == null || !SourceKeyValidator.isSourceKey(target)) {
            return SyncRejectionKind.SYNC_SOURCE_INVALID;
        }

        return isNovelAddress(target, move.url()) ? null : SyncRejectionKind.SYNC_ADDRESS_INVALID;
    }

    private SyncSnapshot snapshotOf(SyncNovelPush novel) {
        SyncSnapshot snapshot = novel.snapshot();

        return new SyncSnapshot(cut(snapshot.title(), TITLE_LENGTH), cutOrNull(snapshot.author(), AUTHOR_LENGTH),
                covers.onSource(novel.source(), snapshot.cover()), statusOf(snapshot.status()));
    }

    private static @Nullable Integer statusOf(@Nullable Integer status) {
        return status == null || status < 0 || status > LAST_STATUS ? null : status;
    }

    private static @Nullable SyncFavorite favoriteOf(SyncNovelPush novel, SyncFindingsResponse findings) {
        SyncFavorite favorite = novel.favorite();

        return favorite == null ? null : new SyncFavorite(favorite.addedAt(),
                findings.stamp(favorite.at(), named(novel), SyncGroup.FAVORITE));
    }

    private static @Nullable SyncText notesOf(SyncNovelPush novel, SyncFindingsResponse findings) {
        SyncText notes = novel.notes();

        return notes == null ? null
                : new SyncText(notes.value(), findings.stamp(notes.at(), named(novel), SyncGroup.NOTES));
    }

    private static @Nullable SyncNumber flagsOf(SyncNovelPush novel, SyncFindingsResponse findings) {
        SyncNumber flags = novel.chapterFlags();

        return flags == null ? null
                : new SyncNumber(flags.value(), findings.stamp(flags.at(), named(novel), SyncGroup.CHAPTER_FLAGS));
    }

    private static @Nullable SyncMove moveOf(SyncNovelPush novel, SyncFindingsResponse findings) {
        SyncMove move = novel.movedTo();

        return move == null ? null
                : new SyncMove(move.source(), move.url(), findings.stamp(move.at(), named(novel), SyncGroup.MOVED_TO));
    }

    /** A cover hash written in capitals is the same hash; anything but a SHA-256 is left out. */
    private static @Nullable SyncCover coverOf(SyncNovelPush novel, SyncFindingsResponse findings) {
        SyncCover cover = novel.customCover();

        if (cover == null) {
            return null;
        }

        String hash = cover.sha256() == null ? null : cover.sha256().toLowerCase(Locale.ROOT);

        if (hash != null && !SHA_256.matcher(hash).matches()) {
            return null;
        }

        return new SyncCover(hash, findings.stamp(cover.at(), named(novel), SyncGroup.CUSTOM_COVER));
    }

    private static List<SyncMembership> memberships(
            SyncNovelId novel, List<SyncMembership> memberships, SyncFindingsResponse findings) {
        return memberships.stream()
                .map(membership -> new SyncMembership(membership.uuid(), membership.member(), findings.stamp(
                        membership.at(), Named.membership(novel, membership.uuid()), SyncGroup.MEMBERSHIP)))
                .toList();
    }

    private static List<SyncChapterPush> chapters(
            SyncNovelId novel, List<SyncChapterPush> chapters, SyncFindingsResponse findings) {
        List<SyncChapterPush> valid = new ArrayList<>();

        for (SyncChapterPush chapter : chapters) {
            Named named = Named.chapter(novel, chapter.url());

            if (isChapterAddress(novel.source(), chapter.url())) {
                valid.add(validChapter(chapter, named, findings));
            } else {
                findings.refuse(named, SyncRejectionKind.SYNC_ADDRESS_INVALID);
            }
        }

        return valid;
    }

    private static SyncChapterPush validChapter(SyncChapterPush chapter, Named named, SyncFindingsResponse findings) {
        SyncFlag read = chapter.read();
        SyncFlag bookmark = chapter.bookmark();
        SyncFinished finished = chapter.finished();
        SyncPosition position = chapter.position();
        SyncReading history = chapter.history();
        double number = Math.abs(chapter.number()) <= LARGEST_NUMBER ? chapter.number() : -1;

        return new SyncChapterPush(chapter.url(), cut(chapter.name(), CHAPTER_NAME_LENGTH), number,
                read == null ? null : new SyncFlag(read.value(), findings.stamp(read.at(), named, SyncGroup.READ)),
                bookmark == null ? null : new SyncFlag(bookmark.value(),
                        findings.stamp(bookmark.at(), named, SyncGroup.BOOKMARK)),
                finished == null ? null : new SyncFinished(finished.value(),
                        findings.stamp(finished.at(), named, SyncGroup.FINISHED)),
                position == null ? null : new SyncPosition(Math.max(0, position.block()),
                        Math.clamp(position.offset(), 0, LAST_OFFSET),
                        findings.stamp(position.at(), named, SyncGroup.POSITION)),
                history == null ? null : new SyncReading(history.readAt(),
                        findings.stamp(history.at(), named, SyncGroup.HISTORY)),
                Math.max(0, chapter.durationAdd()), chapter.finishes());
    }

    private static Named named(SyncNovelPush novel) {
        return Named.novel(new SyncNovelId(novel.source(), novel.url()));
    }

    /** The text cut to a column of this many characters, which PostgreSQL counts by code point. */
    static String cut(String text, int length) {
        return text.codePointCount(0, text.length()) <= length
                ? text
                : text.substring(0, text.offsetByCodePoints(0, length));
    }

    private static @Nullable String cutOrNull(@Nullable String text, int length) {
        return text == null ? null : cut(text, length);
    }

    /**
     * A batch once checked.
     *
     * @param batch     the batch as the server applies it: the entries refused left out, the texts cut, the stamps
     *                  lowered
     * @param findings  what the checks found
     * @param serverNow the server's clock the stamps were lowered to, in epoch milliseconds
     */
    public record Validation(SyncRequest batch, SyncFindingsResponse findings, long serverNow) {}
}
