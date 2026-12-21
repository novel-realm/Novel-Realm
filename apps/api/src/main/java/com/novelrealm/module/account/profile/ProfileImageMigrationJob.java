package com.novelrealm.module.account.profile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.platform.storage.FileStorageService;

/** Opt-in maintenance run. Each image commits independently, so restarting skips completed conversions. */
@Component
@ConditionalOnProperty(name = "app.images.migrate", havingValue = "true")
class ProfileImageMigrationJob implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProfileImageMigrationJob.class);

    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;
    private final FileStorageService files;

    ProfileImageMigrationJob(JdbcClient jdbc, TransactionTemplate transactions, FileStorageService files) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.files = files;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        long cursor = 0;
        int failed = 0;

        while (true) {
            var ids = jdbc.sql("""
                    SELECT id FROM users WHERE id > ? AND
                        ((avatar_url LIKE '/uploads/avatars/%' AND avatar_url NOT LIKE '%.clean.jpg')
                        OR (banner_url LIKE '/uploads/banners/%' AND banner_url NOT LIKE '%.clean.jpg'))
                    ORDER BY id LIMIT 50
                    """).param(cursor).query(Long.class).list();

            if (ids.isEmpty()) break;

            for (Long value : ids) {
                long id = java.util.Objects.requireNonNull(value);

                for (ProfileImageKind kind : ProfileImageKind.values()) {
                    try {
                        transactions.executeWithoutResult(status -> migrate(id, kind));
                    } catch (RuntimeException failure) {
                        failed++;
                        log.warn("Could not migrate {} of member {}", kind, id, failure);
                    }
                }
            }

            cursor = java.util.Objects.requireNonNull(ids.getLast());
        }

        log.info("Profile image migration finished with {} failures", failed);
    }

    void migrate(long id, ProfileImageKind kind) {
        String column = kind == ProfileImageKind.AVATAR ? "avatar_url" : "banner_url";
        jdbc.sql("SELECT " + column + " FROM users WHERE id = ? FOR UPDATE").param(id).query(String.class)
                .optional().ifPresent(previous -> files.cleanProfile(previous, id, kind.directory(), kind.maximumMegabytes())
                        .ifPresent(replacement -> {
                            jdbc.sql("UPDATE users SET " + column + " = ? WHERE id = ?").params(replacement, id).update();
                            files.deleteAfterCommit(previous);
                        }));
    }
}
