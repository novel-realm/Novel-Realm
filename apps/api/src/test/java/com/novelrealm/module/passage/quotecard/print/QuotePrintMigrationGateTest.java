package com.novelrealm.module.passage.quotecard.print;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class QuotePrintMigrationGateTest extends QuotePrintControllerFixtureTest {

    private static final Path MIGRATION = Path.of("../../db/migrations/2026-12-30_56_quote_prints.sql");

    @Autowired private JdbcTemplate scripts;

    @Test
    void replayPreservesPlainQuotesDesignsAndMessagesWhoseSourceWasAlreadyLost() throws IOException {
        beforePrints();
        oldMessages();
        String migration = Files.readString(MIGRATION);
        // Let the test transaction roll back both the old schema and the two migration runs.
        String statements = migration.substring(migration.indexOf("SET LOCAL"), migration.lastIndexOf("COMMIT;"));
        scripts.execute(statements);
        var ids = prints();
        scripts.execute(statements);
        scripts.execute("SET CONSTRAINTS ALL DEFERRED");

        assertThat(prints()).isEqualTo(ids).hasSize(16);
        assertThat(jdbc.sql("""
                SELECT count(*) FROM quote_card c JOIN quote_print q ON q.id = c.print_id
                WHERE q.owner_id = ? AND q.design = c.design AND q.image_url IS NULL AND q.design_photo = c.photo_url
                """).param(users.getFirst()).query(Integer.class).single()).isEqualTo(13);
        assertThat(jdbc.sql("""
                SELECT q.quoted_text FROM social_post p JOIN quote_print q ON q.id = p.print_id
                WHERE p.author_id = ? AND q.text_hash = 'hash'
                """).param(users.getFirst()).query(String.class).list()).hasSize(2);
        assertThat(jdbc.sql("""
                SELECT q.spoiler FROM dm_message m JOIN quote_print q ON q.id = m.print_id
                WHERE m.sender_id = ? ORDER BY m.id
                """).param(users.getFirst()).query(Boolean.class).list()).containsExactly(false, true, true);
        assertThat(jdbc.sql("UPDATE dm_message SET removed_at = NULL WHERE sender_id = ? AND removed_at IS NOT NULL")
                .param(users.getFirst()).update()).as("the team can still bring back what it removed").isOne();

        jdbc.sql("DELETE FROM passage_annotation WHERE user_id = ?").param(users.getFirst()).update();
        assertThat(jdbc.sql("SELECT count(*) FROM insight_mark WHERE user_id = ? AND kind = 'QUOTE'")
                .param(users.getFirst()).query(Integer.class).single()).isEqualTo(4);
    }

    private void beforePrints() {
        scripts.execute("""
                DROP TRIGGER print_android_card ON quote_card;
                ALTER TABLE quote_card ALTER COLUMN print_id DROP NOT NULL;
                DROP TRIGGER social_post_print ON social_post;
                ALTER TABLE social_post DROP CONSTRAINT social_post_shape_check;
                DROP TRIGGER dm_message_print ON dm_message;
                ALTER TABLE dm_message DROP CONSTRAINT dm_message_print_check, ADD COLUMN quote_spoiler boolean;
                """);
        jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset,
                    kind, quoted_text, created_at)
                SELECT chapter_id, user_id, i, 'hash', 0, 4, 'QUOTE', 'Book', now()
                FROM passage_annotation CROSS JOIN generate_series(1, 87) i WHERE id = ?
                """).param(quote).update();
        jdbc.sql("""
                INSERT INTO quote_card(quote_id, design, photo_url)
                SELECT id, '{"schema":2}', '/uploads/quote-cards/old.jpg' FROM passage_annotation
                WHERE user_id = ? ORDER BY id LIMIT 13
                """).param(users.getFirst()).update();
        jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id)
                SELECT a.user_id, 'QUOTE', c.novel_id, c.id, a.id FROM passage_annotation a JOIN chapters c ON c.id = a.chapter_id
                WHERE a.user_id = ? AND a.block_index IN (0, 20)
                """).param(users.getFirst()).update();
    }

    private void oldMessages() {
        long chat = jdbc.sql("INSERT INTO dm_conversation(direct_low, direct_high) VALUES (?, ?) RETURNING id")
                .params(users.getFirst(), users.getLast()).query(Long.class).single();
        jdbc.sql("INSERT INTO dm_member(conversation_id, user_id) VALUES (?, ?), (?, ?)")
                .params(chat, users.getFirst(), chat, users.getLast()).update();
        jdbc.sql("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, novel_id,
                    chapter_id, quote_id, quote_text, removed_at)
                SELECT ?, a.user_id, gen_random_uuid(), repeat('a', 64), 'QUOTE', c.novel_id, c.id, source, a.quoted_text, removed
                FROM passage_annotation a JOIN chapters c ON c.id = a.chapter_id
                CROSS JOIN (VALUES (?, NULL), (-1, NULL), (-2, now())) ids(source, removed)
                WHERE a.id = ? ORDER BY source DESC
                """).params(chat, quote, quote).update();
    }

    private List<Long> prints() {
        return jdbc.sql("SELECT id FROM quote_print WHERE owner_id = ? ORDER BY id").param(users.getFirst()).query((row, index) -> row.getLong(1)).list();
    }
}
