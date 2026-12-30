package com.novelrealm.module.account.directory;

import java.io.IOException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.web.ApiException;

/** Keep immutable local media outside public uploads. Never fetch an external URL supplied by a member. */
@Service
class ReportMediaService {

    private static final Logger log = LoggerFactory.getLogger(ReportMediaService.class);
    private final JdbcClient jdbc;
    private final FileStorageService files;

    ReportMediaService(JdbcClient jdbc, FileStorageService files) {
        this.jdbc = jdbc;
        this.files = files;
    }

    void preserve(long report, Target kind, long target) {
        int position = 0;

        for (String url : sources(kind, target)) {
            if (url == null || !url.startsWith("/uploads/")) continue;

            if (!stored(url) && !copy(report, url)) continue;

            jdbc.sql("INSERT INTO report_attachment(report_id, source, position) VALUES (?, ?, ?)")
                    .params(report, url, position++).update();
        }

        if (position > 0) {
            jdbc.sql("""
                    UPDATE social_report SET evidence = evidence || jsonb_build_object('attachments', (
                        SELECT jsonb_agg(source ORDER BY position) FROM report_attachment WHERE report_id = ?
                    )) WHERE id = ?
                    """).params(report, report).update();
        }
    }

    private List<String> sources(Target kind, long target) {
        return switch (kind) {
            // The feed shows the print a quote left with, the profile the card its author has since made of it.
            case POST -> jdbc.sql("""
                    SELECT url FROM (
                        SELECT url, position FROM social_media WHERE post_id = ?
                        UNION ALL SELECT coalesce(q.image_url, q.design_photo), CASE q.id WHEN p.print_id THEN 0 ELSE 1 END
                        FROM social_post p LEFT JOIN quote_card live ON live.quote_id = p.quote_id
                        JOIN quote_print q ON q.id IN (p.print_id, live.print_id) WHERE p.id = ?
                    ) sources GROUP BY url ORDER BY min(position)
                    """).params(target, target).query(String.class).list();
            case MESSAGE -> jdbc.sql("""
                    SELECT q.image_url FROM dm_message m JOIN quote_print q ON q.id = m.print_id
                    WHERE m.id = ? AND q.image_url IS NOT NULL
                    """).param(target).query(String.class).list();
            case MEMBER -> jdbc.sql("""
                    SELECT avatar_url FROM users WHERE id = ? AND avatar_url IS NOT NULL
                    UNION SELECT banner_url FROM users WHERE id = ? AND banner_url IS NOT NULL ORDER BY 1
                    """).params(target, target).query(String.class).list();
            default -> List.of();
        };
    }

    private boolean copy(long report, String url) {
        var file = files.fileOf(url);

        if (file.isEmpty()) return false;

        try {
            byte[] image = files.evidence(file.get());
            jdbc.sql("INSERT INTO report_image(source, jpeg) VALUES (?, ?) ON CONFLICT DO NOTHING")
                    .params(url, image).update();

            return true;
        } catch (IOException | ApiException failure) {
            log.warn("Unavailable attachment for report {}", report);

            return false;
        }
    }

    private boolean stored(String url) {
        return jdbc.sql("SELECT source FROM report_image WHERE source = ? FOR KEY SHARE").param(url)
                .query(String.class).optional().isPresent();
    }
}
