package com.novelrealm.module.sync.cover;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.sync.failure.SyncErrorKind;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.web.ApiException;

/**
 * The custom covers of the members. An image goes under the SHA-256 of its bytes, which the synced novel rows name, so
 * that a device sends it once and every device of the member finds it by the hash it pulled; its bytes are kept as
 * they came, so that they still hash to their name. A member reads only their own covers, holds at most
 * {@value #MAX_COVERS} of them, each of at most {@value #MAX_MEGABYTES} MB, and an image no novel of theirs names any
 * more goes a day after its upload.
 */
@Service
public class SyncCoverService {

    static final String WEBP = "image/webp";
    static final int MAX_COVERS = 500;
    static final int MAX_MEGABYTES = 2;
    static final String DIRECTORY = "sync-covers";

    private static final String HASH_ALGORITHM = "SHA-256";
    private static final Map<String, MediaType> TYPES = Map.of(
            "jpg", MediaType.IMAGE_JPEG, "png", MediaType.IMAGE_PNG, "webp", MediaType.parseMediaType(WEBP));

    private final SyncCoverRepository covers;
    private final FileStorageService files;
    private final UserDirectoryService users;

    SyncCoverService(SyncCoverRepository covers, FileStorageService files, UserDirectoryService users) {
        this.covers = covers;
        this.files = files;
        this.users = users;
    }

    /**
     * Stores the image of a cover under its hash; the same image sent again changes nothing.
     *
     * @throws ApiException {@code SYNC_COVER_HASH_MISMATCH} when the bytes of the image do not hash to {@code sha256},
     *     {@code SYNC_COVER_QUOTA_REACHED} when the member holds {@value #MAX_COVERS} covers already, and the codes
     *     of an upload that is not a JPEG, PNG or WebP image of at most {@value #MAX_MEGABYTES} MB
     */
    void upload(String email, String sha256, MultipartFile image) {
        String hash = sha256.toLowerCase(Locale.ROOT);

        if (!hash.equals(hashOf(image))) {
            throw new ApiException(SyncErrorKind.SYNC_COVER_HASH_MISMATCH);
        }

        long userId = users.requireIdByEmail(email);

        if (covers.pathOf(userId, hash).isPresent()) {
            return;
        }

        String path = files.storeCover(image, userId, MAX_MEGABYTES);

        if (!files.attach(path, () -> insert(userId, hash, path))) {
            files.deleteAfterCommit(path);
        }
    }

    private boolean insert(long userId, String hash, String path) {
        users.lockWriter(userId);

        if (covers.countOfMember(userId) >= MAX_COVERS) {
            // Another device may have taken the final slot with this same image.
            if (covers.pathOf(userId, hash).isPresent()) return false;

            throw new ApiException(SyncErrorKind.SYNC_COVER_QUOTA_REACHED);
        }

        return covers.insert(userId, hash, path);
    }

    /**
     * @throws ApiException {@code SYNC_COVER_NOT_FOUND} when the member stored no cover under this hash
     */
    @Transactional(readOnly = true)
    StoredCover download(String email, String sha256) {
        long userId = users.requireIdByEmail(email);

        return covers.pathOf(userId, sha256.toLowerCase(Locale.ROOT))
                .flatMap(path -> files.fileOf(path).map(file -> new StoredCover(file, typeOf(path))))
                .orElseThrow(() -> new ApiException(SyncErrorKind.SYNC_COVER_NOT_FOUND));
    }

    /** Forgets the images a day old that no novel of their member names, and deletes their files once committed. */
    @Transactional
    public int purgeUnnamed() {
        List<String> paths = covers.purgeUnnamed();
        paths.forEach(files::deleteAfterCommit);

        return paths.size();
    }

    private static MediaType typeOf(String path) {
        String extension = path.substring(path.lastIndexOf('.') + 1);

        return TYPES.getOrDefault(extension, MediaType.APPLICATION_OCTET_STREAM);
    }

    private static String hashOf(MultipartFile image) {
        try {
            return HexFormat.of().formatHex(digest().digest(image.getBytes()));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance(HASH_ALGORITHM);
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }

    /** The file of a stored cover and its type. */
    record StoredCover(Path file, MediaType type) {}
}
