package com.novelrealm.module.messaging.share;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.messaging.share.MessageShareService.Snapshot;
import com.novelrealm.module.passage.quotecard.print.QuoteCardProjection;

public record MessageShareProjection(Snapshot snapshot, QuoteCardProjection card, @Nullable String chapterTitle,
        @Nullable String author, @Nullable BigDecimal number, boolean hidden, boolean marked) {

    public static @Nullable MessageShareProjection read(ResultSet row) throws SQLException {
        Long novel = row.getObject("novel_id", Long.class);

        if (novel == null) {
            return null;
        }

        return new MessageShareProjection(passage(row), QuoteCardProjection.read(row), row.getString("chapter_title"),
                row.getString("novel_author"), row.getBigDecimal("source_number"),
                row.getBoolean("share_hidden"), row.getBoolean("share_marked"));
    }

    public static Snapshot passage(ResultSet row) throws SQLException {
        return new Snapshot(row.getLong("novel_id"), row.getString("novel_title"), row.getString("cover_url"),
                row.getObject("chapter_id", Long.class), row.getObject("chapter_number", Integer.class), row.getObject("quote_id", Long.class),
                row.getObject("block_index", Integer.class), row.getString("quote_text"), row.getObject("print_id", Long.class),
                row.getBoolean("is_spoiler"));
    }

    public MessageShareResponse located(LocatorProjection locators, boolean reveal, boolean preview) {
        var book = locators.book(snapshot.novelId(), snapshot.chapterId());
        var edition = book == null ? null : book.novel();
        long work = edition == null ? snapshot.novelId() : edition.novelId();
        var chapter = locators.chapter(snapshot.chapterId());
        boolean quote = snapshot.quoteId() != null;
        var title = quote ? chapterTitle : chapter == null ? null : chapter.title();
        var source = quote ? number : chapter == null ? null : chapter.number();
        var writer = quote ? author : book == null ? null : book.author();
        var located = quote && chapter != null ? chapter.printed(number, title) : chapter;
        boolean veil = !reveal && (hidden || (preview && marked));

        return new MessageShareResponse(work, snapshot.novelTitle(), snapshot.coverUrl(),
                veil ? null : snapshot.chapterId(), snapshot.chapterNumber(), veil ? null : snapshot.quoteId(),
                veil ? null : snapshot.blockIndex(), veil ? null : snapshot.quoteText(), veil, marked,
                edition, veil ? null : located, writer, veil ? null : title,
                chapter == null ? null : source == null, source, veil ? null : card.card(), veil ? null : card.print(), null, null);
    }
}
