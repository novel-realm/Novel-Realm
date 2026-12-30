package com.novelrealm.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

class FileStorageServiceTest {

    private static final byte[] BROKEN = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0};
    private static final byte[] PNG = image("png");
    private static final byte[] JPEG = image("jpg");

    private static byte[] image(String type) {
        var bytes = new ByteArrayOutputStream();

        try {
            ImageIO.write(new BufferedImage(1600, 100, BufferedImage.TYPE_INT_RGB), type, bytes);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }

        return bytes.toByteArray();
    }

    /** A red image of 2 by 3 pixels. */
    private static final byte[] WEBP = Base64.getDecoder()
            .decode("UklGRh4AAABXRUJQVlA4TBEAAAAvAYAAAAdQlCIXpf+BiOh/AAA=");
    private static final String AVATARS = "avatars";
    private static final String BANNERS = "banners";
    private static final String POSTS = "posts";
    private static final int COVER_MEGABYTES = 2;
    private static final int AVATAR_MEGABYTES = 2;
    private static final int BANNER_MEGABYTES = 4;
    private static final int AVATAR_LIMIT = AVATAR_MEGABYTES * 1024 * 1024;

    @TempDir
    private Path workspace;

    private Path uploads;
    private FileStorageService storage;
    private final TransactionOperations transactions = mock(TransactionOperations.class);

    @BeforeEach
    void createStorage() {
        uploads = workspace.resolve("uploads");
        storage = new FileStorageService(uploads.toString(), transactions);
    }

    @AfterEach
    void leaveNoTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void anAvatarIsResizedAndRewrittenAsJpeg() throws IOException {
        String publicUrl = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);

        assertThat(ImageIO.read(storage.fileOf(publicUrl).orElseThrow().toFile()).getWidth()).isEqualTo(400);
        assertThat(publicUrl).startsWith("/uploads/avatars/u7-").endsWith(".clean.jpg");
        assertThat(uploads.resolve(publicUrl.substring(FileStorageService.PUBLIC_PREFIX.length()))).exists();
    }

    @Test
    void aBannerIsWrittenUnderBannersWhateverItsAnnouncedName() {
        assertThatThrownBy(() -> storage.storeImage(file(WEBP), 7L, BANNERS, BANNER_MEGABYTES))
                .isInstanceOf(ApiException.class);
        assertThat(storage.storeImage(file(PNG), 7L, BANNERS, BANNER_MEGABYTES)).startsWith("/uploads/banners/");
        assertThat(storage.storeImage(file(JPEG), 7L, BANNERS, BANNER_MEGABYTES)).endsWith(".jpg");
    }

    @Test
    void aMissingOrUnknownFileIsRefused() {
        assertThatThrownBy(() -> storage.storeImage(file(new byte[0]), 7L, AVATARS, AVATAR_MEGABYTES))
                .isInstanceOfSatisfying(ApiException.class, failure -> assertThat(failure.code()).isEqualTo(Platform.UPLOAD_MISSING));
        byte[] gif = {'G', 'I', 'F', '8'};
        assertThatThrownBy(() -> storage.storeImage(file(gif), 7L, AVATARS, AVATAR_MEGABYTES))
                .isInstanceOfSatisfying(ApiException.class, failure -> assertThat(failure.code()).isEqualTo(Platform.UPLOAD_UNSUPPORTED_FORMAT));
    }

    @Test
    void anAvatarOverTwoMegabytesIsRefusedWithItsLimit() {
        byte[] large = new byte[AVATAR_LIMIT + 1];
        System.arraycopy(PNG, 0, large, 0, PNG.length);

        assertThatThrownBy(() -> storage.storeImage(file(large), 7L, AVATARS, AVATAR_MEGABYTES))
                .isInstanceOfSatisfying(ApiException.class, failure -> {
                    assertThat(failure.code()).isEqualTo(Platform.UPLOAD_TOO_LARGE);
                    assertThat(failure.args().get("maxMegabytes")).isEqualTo(AVATAR_MEGABYTES);
                });
        assertThat(storage.storeImage(file(large), 7L, BANNERS, BANNER_MEGABYTES)).endsWith(".clean.jpg");
    }

    @Test
    void anImageWithASignatureButNoPixelsHasItsOwnError() {
        assertThatThrownBy(() -> storage.readEncodedImage(file(BROKEN), AVATAR_MEGABYTES))
                .isInstanceOfSatisfying(ApiException.class, failure -> assertThat(failure.code()).isEqualTo(Platform.IMAGE_UNREADABLE));
    }

    @Test
    void aCoverKeepsItsBytesWhetherItIsAJpegAPngOrAWebp() {
        assertThat(stored(storage.storeCover(file(JPEG), 7L, COVER_MEGABYTES))).hasExtension("jpg").hasBinaryContent(JPEG);
        assertThat(stored(storage.storeCover(file(PNG), 7L, COVER_MEGABYTES))).hasExtension("png").hasBinaryContent(PNG);
        assertThat(stored(storage.storeCover(file(WEBP), 7L, COVER_MEGABYTES))).hasExtension("webp").hasBinaryContent(WEBP);
    }

    @Test
    void aCoverThatIsNoImageOrWhoseJpegStopsInItsHeaderIsRefused() {
        byte[] gif = {'G', 'I', 'F', '8'};
        assertThatThrownBy(() -> storage.storeCover(file(gif), 7L, COVER_MEGABYTES))
                .isInstanceOfSatisfying(ApiException.class, failure -> assertThat(failure.code()).isEqualTo(Platform.UPLOAD_UNSUPPORTED_FORMAT));
        byte[] truncated = Arrays.copyOf(JPEG, 200);
        assertThatThrownBy(() -> storage.storeCover(file(truncated), 7L, COVER_MEGABYTES))
                .isInstanceOfSatisfying(ApiException.class, failure -> assertThat(failure.code()).isEqualTo(Platform.IMAGE_UNREADABLE));
        assertThat(uploads).doesNotExist();
    }

    @Test
    void deleteRemovesAStoredFile() {
        String publicUrl = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);

        storage.deleteIfLocal(publicUrl);

        assertThat(uploads.resolve(publicUrl.substring(FileStorageService.PUBLIC_PREFIX.length()))).doesNotExist();
    }

    @Test
    void aStoredFileIsFoundByItsPublicPathAndNothingOutsideTheUploadsIs() throws IOException {
        String publicUrl = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);
        Files.writeString(workspace.resolve("secret.txt"), "keep");

        assertThat(storage.fileOf(publicUrl)).hasValueSatisfying(file -> assertThat(file).hasBinaryContent(ImageEncodingService.encode(PNG, 400).jpeg()));
        assertThat(storage.fileOf("/uploads/../secret.txt")).isEmpty();
        assertThat(storage.fileOf("/uploads/avatars/missing.png")).isEmpty();
        assertThat(storage.fileOf("https://lh3.googleusercontent.com/picture")).isEmpty();
    }

    @Test
    void deleteIgnoresAnExternalUrlAndAPathOutsideTheUploads() throws IOException {
        Path secret = Files.writeString(workspace.resolve("secret.txt"), "keep");

        storage.deleteIfLocal("/uploads/../secret.txt");
        storage.deleteIfLocal("https://lh3.googleusercontent.com/picture");
        storage.deleteIfLocal(null);

        assertThat(secret).exists();
    }

    @Test
    void aDeletionInATransactionWaitsForTheCommit() {
        String publicUrl = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);
        TransactionSynchronizationManager.initSynchronization();

        storage.deleteAfterCommit(publicUrl);

        assertThat(stored(publicUrl)).as("before the commit").exists();
        complete(TransactionSynchronization.STATUS_COMMITTED);
        assertThat(stored(publicUrl)).as("after the commit").doesNotExist();
    }

    @Test
    void aRolledBackDeletionKeepsTheFile() {
        String publicUrl = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);
        TransactionSynchronizationManager.initSynchronization();

        storage.deleteAfterCommit(publicUrl);
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(stored(publicUrl)).exists();
    }

    @Test
    void outsideATransactionTheDeletionIsImmediate() {
        String publicUrl = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);

        storage.deleteAfterCommit(publicUrl);

        assertThat(stored(publicUrl)).doesNotExist();
    }

    @Test
    void aFileWrittenBeforeTheTransactionIsRemovedIfItCannotStart() {
        String avatar = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);
        var unavailable = new CannotCreateTransactionException("Connection refused");
        when(transactions.execute(any())).thenThrow(unavailable);

        assertThatThrownBy(() -> storage.attach(avatar, () -> avatar)).isSameAs(unavailable);
        assertThat(stored(avatar)).doesNotExist();
    }

    @Test
    void aFileStoredInARolledBackTransactionIsRemovedAndOneCommittedStays() {
        TransactionSynchronizationManager.initSynchronization();
        String rolledBack = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);
        TransactionSynchronizationManager.initSynchronization();
        String committed = storage.storeBytes(JPEG, 7L, POSTS, "jpg");
        complete(TransactionSynchronization.STATUS_COMMITTED);

        assertThat(stored(rolledBack)).doesNotExist();
        assertThat(stored(committed)).exists();
    }

    @Test
    void deletingTheFilesOfAnOwnerReachesEveryDirectoryAndNoOtherOwner() throws IOException {
        String avatar = storage.storeImage(file(PNG), 7L, AVATARS, AVATAR_MEGABYTES);
        String post = storage.storeBytes(JPEG, 7L, POSTS, "jpg");
        String neighbour = storage.storeBytes(JPEG, 70L, POSTS, "jpg");
        Path withoutOwner = Files.write(uploads.resolve(POSTS).resolve("7-cover.jpg"), JPEG);

        storage.deleteUnpublishedAfterCommit(7L, List.of());

        assertThat(stored(avatar)).doesNotExist();
        assertThat(stored(post)).doesNotExist();
        assertThat(stored(neighbour)).as("the file of the owner 70").exists();
        assertThat(withoutOwner).exists();
    }

    @Test
    void deletingTheFilesOfAnOwnerWithoutUploadsDoesNothing() {
        storage.deleteUnpublishedAfterCommit(7L, List.of());

        assertThat(uploads).doesNotExist();
    }

    private Path stored(String publicUrl) {
        return uploads.resolve(publicUrl.substring(FileStorageService.PUBLIC_PREFIX.length()));
    }

    /** Ends the transaction the test opened, as the transaction manager does once it commits or rolls back. */
    private static void complete(int status) {
        List<TransactionSynchronization> registered = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();

        registered.forEach(synchronization -> synchronization.afterCompletion(status));
    }

    private static MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "picture.gif", "image/gif", content);
    }
}
