package com.novelrealm.module.passage.quotecard.print;

import java.util.HashSet;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.platform.storage.FileStorageService;

@Service
public class QuotePrintCleanupService {

    private static final String FREE = """
            NOT EXISTS (SELECT FROM quote_card WHERE print_id = q.id)
            AND NOT EXISTS (SELECT FROM social_post WHERE print_id = q.id)
            AND NOT EXISTS (SELECT FROM dm_message WHERE print_id = q.id)
            """;
    private static final String EXPIRED = "q.created_at < now() - interval '1 day'";

    private final JdbcClient jdbc;
    private final FileStorageService files;

    QuotePrintCleanupService(JdbcClient jdbc, FileStorageService files) {
        this.jdbc = jdbc;
        this.files = files;
    }

    /** Lock the same owners as uploads and sends before checking the pointers again. */
    @Scheduled(cron = "0 20 * * * *")
    @Transactional
    public void sweep() {
        var owners = jdbc.sql("""
                SELECT id FROM users WHERE id IN (
                    SELECT q.owner_id FROM quote_print q WHERE %s AND %s
                ) ORDER BY id FOR UPDATE SKIP LOCKED
                """.formatted(EXPIRED, FREE)).query(Long.class).list();

        owners.forEach(owner -> remove(owner, EXPIRED));
    }

    /** An upload may still be on its way to a post or a message. Give it the same day as a post image. */
    public void prune(long owner) {
        remove(owner, "(q.quote_id IS NULL OR q.design IS NOT NULL)");
    }

    /** What left stays without its source photo, which only its author could see. The account takes the file with it. */
    public void closeAccount(long owner) {
        prune(owner);
        jdbc.sql("UPDATE quote_print SET photo_url = NULL WHERE owner_id = ?").param(owner).update();
    }

    private void remove(long owner, String condition) {
        var removed = new HashSet<>(jdbc.sql("""
                WITH dropped AS (
                    DELETE FROM quote_print q WHERE owner_id = ? AND %s AND %s
                    RETURNING image_url, photo_url, design_photo
                )
                SELECT unnest(ARRAY[image_url, photo_url, design_photo]) FROM dropped
                """.formatted(condition, FREE)).param(owner).query((row, index) -> row.getString(1)).list());
        removed.remove(null);

        if (removed.isEmpty()) {
            return;
        }

        // Completing a design can give several prints the same files.
        removed.removeAll(jdbc.sql("""
                SELECT unnest(ARRAY[image_url, photo_url, design_photo]) FROM quote_print WHERE owner_id = ?
                """).param(owner).query((row, index) -> row.getString(1)).list());
        removed.forEach(files::deleteAfterCommit);
    }
}
