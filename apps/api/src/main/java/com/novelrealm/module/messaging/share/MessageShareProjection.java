package com.novelrealm.module.messaging.share;

import java.sql.ResultSet;
import java.sql.SQLException;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.messaging.share.MessageShareService.Snapshot;
import com.novelrealm.module.passage.quotecard.QuoteCardResponse;

/** The saved excerpt and book, together with the current design and the viewer's gate. */
public record MessageShareProjection(Snapshot snapshot, @Nullable QuoteCardResponse card,
        boolean hidden, boolean marked) {

    public static @Nullable MessageShareProjection read(ResultSet row) throws SQLException {
        Long novel = row.getObject("novel_id", Long.class);

        if (novel == null) {
            return null;
        }

        var snapshot = new Snapshot(novel, row.getString("novel_title"), row.getString("cover_url"),
                row.getObject("chapter_id", Long.class), row.getObject("chapter_number", Integer.class), row.getObject("quote_id", Long.class),
                row.getObject("block_index", Integer.class), row.getString("quote_text"));

        return new MessageShareProjection(snapshot, QuoteCardResponse.read(row),
                row.getBoolean("share_hidden"), row.getBoolean("share_marked"));
    }

    public MessageShareResponse located(LocatorProjection locators, boolean reveal, boolean preview) {
        var book = locators.book(snapshot.novelId(), snapshot.chapterId());
        var edition = book == null ? null : book.novel();
        long work = edition == null ? snapshot.novelId() : edition.novelId();
        var chapter = locators.chapter(snapshot.chapterId());
        boolean veil = !reveal && (hidden || (preview && marked));

        return new MessageShareResponse(work, snapshot.novelTitle(), snapshot.coverUrl(),
                veil ? null : snapshot.chapterId(), snapshot.chapterNumber(), veil ? null : snapshot.quoteId(),
                veil ? null : snapshot.blockIndex(), veil ? null : snapshot.quoteText(), veil, marked,
                edition, veil ? null : chapter, book == null ? null : book.author(),
                veil || chapter == null ? null : chapter.title(),
                chapter == null ? null : chapter.number() == null, chapter == null ? null : chapter.number(),
                veil ? null : card);
    }
}
