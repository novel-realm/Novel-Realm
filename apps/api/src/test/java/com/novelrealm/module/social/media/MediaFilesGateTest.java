package com.novelrealm.module.social.media;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.storage.ImageEncodingService.EncodedImage;

/**
 * The image files of the Fil follow the outcome of the transaction (#198): an upload rolled back leaves no file, and a
 * sweep rolled back keeps the files of the rows it restores. Each call runs in a transaction of its own, against the
 * PostgreSQL container and the test uploads.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class MediaFilesGateTest {

    private static final Path UPLOADS = Path.of("build/test-uploads");
    private static final String PUBLIC_PREFIX = "/uploads/";

    @Autowired private JdbcClient jdbc;
    @Autowired private SocialMediaService media;
    @Autowired private MediaOrphanJob orphans;
    @Autowired private FileStorageService files;
    @Autowired private TransactionTemplate transaction;

    private String email;
    private long member;
    private @Nullable String uploaded;

    /** A member of three days who accepted the rules, so that the image gate lets the upload through. */
    @BeforeEach
    void createMember() {
        String pseudo = "media-" + UUID.randomUUID().toString().substring(0, 8);
        email = pseudo + "@probe.test";
        member = jdbc.sql("""
                INSERT INTO users(pseudo, email, provider, created_at, updated_at)
                VALUES (?, ?, 'LOCAL', now() - interval '3 days', now()) RETURNING id
                """).params(pseudo, email).query(Long.class).single();
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(member).update();
    }

    @AfterEach
    void removeMemberAndFile() throws IOException {
        jdbc.sql("DELETE FROM users WHERE id = ?").param(member).update();

        if (uploaded != null) {
            Files.deleteIfExists(stored(uploaded));
        }
    }

    @Test
    void aRolledBackUploadLeavesNoFile() {
        transaction.executeWithoutResult(status -> {
            uploaded = media.upload(email, png()).url();
            status.setRollbackOnly();
        });

        assertThat(rows()).isZero();
        assertThat(stored(Objects.requireNonNull(uploaded))).as("a file no row names, which the sweep could never find")
                .doesNotExist();
    }

    @Test
    void aCommittedUploadKeepsItsFile() {
        uploaded = media.upload(email, png()).url();

        assertThat(rows()).isOne();
        assertThat(stored(uploaded)).exists();
    }

    @Test
    void aRolledBackSweepKeepsTheFilesOfTheRowsItRestores() {
        uploaded = media.upload(email, png()).url();
        ageUploads();

        transaction.executeWithoutResult(status -> {
            orphans.sweep();
            status.setRollbackOnly();
        });

        assertThat(rows()).isOne();
        assertThat(stored(uploaded)).as("the file of a row the rollback restored").exists();
    }

    @Test
    void aCommittedSweepDeletesTheRowsAndThenTheirFiles() {
        uploaded = media.upload(email, png()).url();
        ageUploads();

        orphans.sweep();

        assertThat(rows()).isZero();
        assertThat(stored(uploaded)).doesNotExist();
    }

    private void ageUploads() {
        jdbc.sql("UPDATE social_media SET created_at = now() - interval '2 days' WHERE owner_id = ?")
                .param(member)
                .update();
    }

    private long rows() {
        return jdbc.sql("SELECT count(*) FROM social_media WHERE owner_id = ?").param(member).query(Long.class).single();
    }

    private static Path stored(String url) {
        return UPLOADS.resolve(url.substring(PUBLIC_PREFIX.length()));
    }

    private EncodedImage png() {
        var bytes = new ByteArrayOutputStream();

        try {
            ImageIO.write(new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB), "png", bytes);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }

        return files.readEncodedImage(new MockMultipartFile("image", "picture.png", "image/png", bytes.toByteArray()), 8);
    }
}
