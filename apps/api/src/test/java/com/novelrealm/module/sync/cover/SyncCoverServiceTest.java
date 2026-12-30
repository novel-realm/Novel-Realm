package com.novelrealm.module.sync.cover;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.web.ApiException;

@DataJpaTest
@Import({PostgresContainerConfiguration.class, SyncCoverService.class, FileStorageService.class})
class SyncCoverServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final String OTHER = "other@example.com";
    private static final byte[] PNG = png(3);
    private static final String COVER_HASH = sha256(PNG);

    /** A red image of 2 by 3 pixels. */
    private static final byte[] WEBP = Base64.getDecoder()
            .decode("UklGRh4AAABXRUJQVlA4TBEAAAAvAYAAAAdQlCIXpf+BiOh/AAA=");

    @Autowired
    private SyncCoverService covers;

    @Autowired
    private JdbcClient jdbc;

    @MockitoBean
    private UserDirectoryService users;

    private long reader;

    @BeforeEach
    void signIn() {
        reader = insertUser("reader", EMAIL);
        when(users.requireIdByEmail(EMAIL)).thenReturn(reader);
        when(users.requireIdByEmail(OTHER)).thenReturn(insertUser("other", OTHER));
    }

    @Test
    void takesAnImageWhoseBytesHashToTheHashItIsSentUnderWhateverItsCase() throws IOException {
        assertThatCode(() -> covers.upload(EMAIL, COVER_HASH, image(PNG))).doesNotThrowAnyException();
        assertThatCode(() -> covers.upload(EMAIL, COVER_HASH.toUpperCase(Locale.ROOT), image(PNG)))
                .doesNotThrowAnyException();

        SyncCoverService.StoredCover stored = covers.download(EMAIL, COVER_HASH);
        assertThat(Files.readAllBytes(stored.file())).isEqualTo(PNG);
        assertThat(stored.type()).isEqualTo(MediaType.IMAGE_PNG);
        assertThat(coversOf(reader)).isEqualTo(1);
    }

    @Test
    void givesAWebpBackByteForByteUnderItsHash() throws IOException {
        covers.upload(EMAIL, sha256(WEBP), image(WEBP));

        SyncCoverService.StoredCover stored = covers.download(EMAIL, sha256(WEBP));
        assertThat(Files.readAllBytes(stored.file())).isEqualTo(WEBP);
        assertThat(stored.type()).isEqualTo(MediaType.parseMediaType("image/webp"));
    }

    @Test
    void refusesAFileThatIsNoJpegPngNorWebpAndAPngCutShort() {
        assertRefused("GIF89a".getBytes(StandardCharsets.US_ASCII), "UPLOAD_UNSUPPORTED_FORMAT");
        assertRefused(Arrays.copyOf(PNG, 20), "IMAGE_UNREADABLE");

        assertThat(coversOf(reader)).isZero();
    }

    @Test
    void refusesAnImageSentUnderAnotherHash() {
        assertThatThrownBy(() -> covers.upload(EMAIL, COVER_HASH, image(png(4))))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).code().name())
                .isEqualTo("SYNC_COVER_HASH_MISMATCH");
    }

    @Test
    void findsNoCoverYetNorTheCoverOfAnotherMember() {
        assertThatThrownBy(() -> covers.download(EMAIL, COVER_HASH))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).code().name())
                .isEqualTo("SYNC_COVER_NOT_FOUND");

        covers.upload(EMAIL, COVER_HASH, image(PNG));

        assertThatThrownBy(() -> covers.download(OTHER, COVER_HASH))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).code().name())
                .isEqualTo("SYNC_COVER_NOT_FOUND");
    }

    @Test
    void refusesANewCoverPastTheQuotaAndTakesAgainOneItHolds() {
        covers.upload(EMAIL, COVER_HASH, image(PNG));
        addOtherCovers();
        byte[] another = png(5);

        assertThatCode(() -> covers.upload(EMAIL, COVER_HASH, image(PNG))).doesNotThrowAnyException();
        assertThatThrownBy(() -> covers.upload(EMAIL, sha256(another), image(another)))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).code().name())
                .isEqualTo("SYNC_COVER_QUOTA_REACHED");
    }

    @Test
    void theSameCoverFromAnotherDeviceCanTakeTheLastSlotDuringTheUpload() {
        addOtherCovers();
        doAnswer(call -> {
            jdbc.sql("INSERT INTO member_cover (user_id, sha256, path) VALUES (?, ?, '/uploads/sync-covers/first.png')")
                    .params(reader, COVER_HASH).update();

            return null;
        }).when(users).lockWriter(reader);

        covers.upload(EMAIL, COVER_HASH, image(PNG));

        assertThat(coversOf(reader)).isEqualTo(500);
        assertThat(jdbc.sql("SELECT path FROM member_cover WHERE user_id = ? AND sha256 = ?")
                .params(reader, COVER_HASH).query(String.class).single()).isEqualTo("/uploads/sync-covers/first.png");
    }

    private void addOtherCovers() {
        jdbc.sql("""
                INSERT INTO member_cover (user_id, sha256, path)
                SELECT :user, lpad(to_hex(n), 64, '0'), '/uploads/sync-covers/none' FROM generate_series(1, 499) n
                """).param("user", reader).update();
    }

    @Test
    void forgetsTheImagesNoNovelNamesADayAfterTheirUpload() {
        covers.upload(EMAIL, COVER_HASH, image(PNG));
        byte[] named = png(6);
        covers.upload(EMAIL, sha256(named), image(named));
        byte[] recent = png(7);
        covers.upload(EMAIL, sha256(recent), image(recent));
        jdbc.sql("UPDATE member_cover SET created_at = now() - INTERVAL '2 days' WHERE sha256 <> :recent")
                .param("recent", sha256(recent)).update();
        jdbc.sql("""
                INSERT INTO member_novel (user_id, source, address, title, custom_cover, seq)
                VALUES (:user, 'romans', '/saga', 'Saga', :cover, 1)
                """).param("user", reader).param("cover", sha256(named)).update();

        int purged = covers.purgeUnnamed();

        assertThat(purged).isEqualTo(1);
        assertThat(coversOf(reader)).isEqualTo(2);
        assertThatThrownBy(() -> covers.download(EMAIL, COVER_HASH)).isInstanceOf(ApiException.class);
    }

    private void assertRefused(byte[] content, String code) {
        assertThatThrownBy(() -> covers.upload(EMAIL, sha256(content), image(content)))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).code().name())
                .isEqualTo(code);
    }

    private long coversOf(long user) {
        return jdbc.sql("SELECT count(*) FROM member_cover WHERE user_id = :user").param("user", user)
                .query(Long.class).single();
    }

    private long insertUser(String pseudo, String email) {
        return jdbc.sql("""
                INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                VALUES (:pseudo, :email, 'LOCAL', now(), now()) RETURNING id
                """).param("pseudo", pseudo).param("email", email).query(Long.class).single();
    }

    private static MockMultipartFile image(byte[] content) {
        return new MockMultipartFile("image", "cover.png", "image/png", content);
    }

    /** A PNG of one pixel per side and colour, so that each size is another image. */
    private static byte[] png(int size) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB), "png", bytes);

            return bytes.toByteArray();
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }
}
