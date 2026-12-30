package com.novelrealm.platform.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.multipart.MultipartFile;

import com.novelrealm.platform.storage.ImageEncodingService.EncodedImage;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/**
 * The uploaded images on disk: they are written under the upload directory, which {@link UploadsConfig} serves under
 * {@code /uploads/**}, and the database keeps their public path. The format is read from the first bytes
 * of the file, never from the name or the content type the client announces.
 */
@Service
public class FileStorageService {

    static final String PUBLIC_PREFIX = "/uploads/";

    private final Path root;
    private final TransactionOperations transactions;

    FileStorageService(@Value("${app.upload-dir:uploads}") String uploadDirectory, TransactionOperations transactions) {
        this.root = Paths.get(uploadDirectory).toAbsolutePath().normalize();
        this.transactions = transactions;
    }

    /**
     * Stores an image of an owner under this directory of the uploads, within its size limit, and returns its public
     * path.
     *
     * @throws ApiException when the file is missing, too large, or not a JPEG, PNG or WebP image
     */
    public String storeImage(MultipartFile file, Long ownerId, String directory, int maximumMegabytes) {
        return storeProfile(ImageUploadValidator.read(file, maximumMegabytes).bytes, ownerId, directory);
    }

    /**
     * A private sync cover must round-trip byte for byte under its original content hash. A JPEG or a PNG must decode;
     * a WebP is taken on its signature, since the Java runtime has no reader for it.
     *
     * @throws ApiException for a missing, oversized or unsupported image, and for an unreadable JPEG or PNG
     */
    public String storeCover(MultipartFile file, long owner, int maximumMegabytes) {
        var image = ImageUploadValidator.read(file, maximumMegabytes);

        if (!image.extension.equals("webp")) {
            ImageEncodingService.checkDecodable(image.bytes);
        }

        return storeBytes(image.bytes, owner, "sync-covers", image.extension);
    }

    private String storeProfile(byte[] upload, long owner, String directory) {
        int edge = switch (directory) {
            case "avatars" -> 400;
            case "banners" -> 1500;
            default -> throw new IllegalArgumentException("Unknown profile directory");
        };

        return storeBytes(ImageEncodingService.encode(upload, edge).jpeg(), owner, directory, "clean.jpg");
    }

    /** Re-encode a legacy local upload only once. External pictures and already converted files are never migrated. */
    public Optional<String> cleanProfile(String url, long owner, String directory, int maximumMegabytes) {
        if (!url.startsWith(PUBLIC_PREFIX + directory + "/") || url.endsWith(".clean.jpg")) return Optional.empty();

        Path file = fileOf(url).orElseThrow();

        if (!root.resolve(directory).equals(file.getParent()) || Files.isSymbolicLink(file)) {
            throw new IllegalArgumentException("Invalid profile path");
        }

        try {
            if (Files.size(file) > ImageUploadValidator.BYTES_PER_MEGABYTE * maximumMegabytes) throw new ApiException(Platform.IMAGE_TOO_LARGE);

            byte[] bytes = Files.readAllBytes(file);

            ImageUploadValidator.extension(bytes);

            String replacement = storeProfile(bytes, owner, directory);
            ImageUploadValidator.decode(Files.readAllBytes(fileOf(replacement).orElseThrow()), null);

            return Optional.of(replacement);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /**
     * Reads an uploaded image within its size limit and writes it again as a JPEG of at most {@link ImageEncodingService#LONG_EDGE} pixels
     * on its long edge, which leaves every metadata behind, location included, and measures its average colour for the
     * placeholder a client draws first. The caller reads it before its transaction and stores it with {@link #storeBytes}.
     *
     * @throws ApiException for a missing, oversized, unsupported or unreadable image
     */
    public EncodedImage readEncodedImage(MultipartFile file, int maximumMegabytes) {
        return ImageEncodingService.encode(ImageUploadValidator.read(file, maximumMegabytes).bytes, ImageEncodingService.LONG_EDGE);
    }

    /**
     * Stores bytes the caller produced, such as a re-encoded image, and returns their public path. When the transaction
     * that stores the path rolls back, the file goes with it.
     */
    public String storeBytes(byte[] bytes, Long ownerId, String directory, String extension) {
        String fileName = "u%d-%s.%s".formatted(ownerId, UUID.randomUUID(), extension);
        Path file = root.resolve(directory).resolve(fileName);

        try {
            Files.createDirectories(file.getParent());
            Files.write(file, bytes);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not write the uploaded file", exception);
        }

        UploadCleanupListener.afterRollback(() -> UploadCleanupListener.deleteQuietly(file));

        return PUBLIC_PREFIX + directory + "/" + fileName;
    }

    /** A file written before its transaction needs cleanup even if the database cannot start the write. */
    public <T> T attach(String path, Supplier<T> write) {
        try {
            return Objects.requireNonNull(transactions.execute(status -> {
                UploadCleanupListener.afterRollback(() -> deleteIfLocal(path));

                return write.get();
            }));
        } catch (CannotCreateTransactionException failure) {
            deleteIfLocal(path);

            throw failure;
        }
    }

    /**
     * Deletes a stored file from its public path once the transaction that stops naming it commits, so that a rollback
     * keeps the file of the row it restores; outside a transaction, at once.
     */
    public void deleteAfterCommit(@Nullable String publicUrl) {
        UploadCleanupListener.afterCommit(() -> deleteIfLocal(publicUrl));
    }

    /** Sweep private and orphaned files by owner, keeping the exact paths of images on retained posts. */
    public void deleteUnpublishedAfterCommit(long ownerId, List<String> published) {
        Set<String> retained = Set.copyOf(published);
        UploadCleanupListener.afterCommit(() -> UploadCleanupListener.deleteUnpublished(root, ownerId, retained));
    }

    /** The stored file at a public path, while it is on disk; a path that leaves the upload directory names none. */
    public Optional<Path> fileOf(String publicUrl) {
        if (!publicUrl.startsWith(PUBLIC_PREFIX)) {
            return Optional.empty();
        }

        Path target = root.resolve(publicUrl.substring(PUBLIC_PREFIX.length())).normalize();

        return target.startsWith(root) && Files.isRegularFile(target) ? Optional.of(target) : Optional.empty();
    }

    /**
     * Deletes a stored file from its public path. An external URL (a Google picture) or a path that leaves the upload
     * directory is ignored, and so is a disk error: a file left orphaned on disk is better than a failed request.
     */
    void deleteIfLocal(@Nullable String publicUrl) {
        if (publicUrl == null || !publicUrl.startsWith(PUBLIC_PREFIX)) {
            return;
        }

        Path target = root.resolve(publicUrl.substring(PUBLIC_PREFIX.length())).normalize();

        if (target.startsWith(root)) {
            UploadCleanupListener.deleteQuietly(target);
        }
    }

    /** Apply the same metadata removal to legacy report attachments. */
    public byte[] evidence(Path file) throws IOException {
        if (!file.normalize().startsWith(root) || Files.isSymbolicLink(file) || Files.size(file) > 16 * ImageUploadValidator.BYTES_PER_MEGABYTE) {
            throw new ApiException(Platform.IMAGE_UNREADABLE);
        }

        return ImageEncodingService.encode(Files.readAllBytes(file), ImageEncodingService.LONG_EDGE).jpeg();
    }
}
