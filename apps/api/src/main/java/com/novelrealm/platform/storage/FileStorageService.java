package com.novelrealm.platform.storage;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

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

    /** The long edge of a re-encoded image, and its JPEG quality. */
    static final int LONG_EDGE = 2048;
    static final float QUALITY = 0.85f;

    private static final String FILE_NAME = "u%d-%s.%s";
    private static final long BYTES_PER_MEGABYTE = 1024L * 1024;
    private static final String WEBP = "webp";

    /** The first bytes of each format, in hexadecimal: 0x89 then "PNG" for PNG, "RIFF" then "WEBP" at 8 for WebP. */
    private static final List<ImageFormat> FORMATS = List.of(
            new ImageFormat("jpg", List.of(new Signature(0, "FFD8FF"))),
            new ImageFormat("png", List.of(new Signature(0, "89504E470D0A1A0A"))),
            new ImageFormat(WEBP, List.of(new Signature(0, "52494646"), new Signature(8, "57454250"))));

    private final Path root;

    FileStorageService(@Value("${app.upload-dir:uploads}") String uploadDirectory) {
        this.root = Paths.get(uploadDirectory).toAbsolutePath().normalize();
    }

    /**
     * Stores an image of an owner under this directory of the uploads, within its size limit, and returns its public
     * path.
     *
     * @throws ApiException when the file is missing, too large, or not a JPEG, PNG or WebP image
     */
    public String storeImage(MultipartFile file, Long ownerId, String directory, int maximumMegabytes) {
        return storeProfile(readImage(file, maximumMegabytes), ownerId, directory);
    }

    /**
     * A private sync cover must round-trip byte for byte under its original content hash. A JPEG or a PNG must decode;
     * a WebP is taken on its signature, since the Java runtime has no reader for it.
     *
     * @throws ApiException for a missing, oversized or unsupported image, and for an unreadable JPEG or PNG
     */
    public String storeCover(MultipartFile file, long owner, int maximumMegabytes) {
        byte[] bytes = readImage(file, maximumMegabytes);
        String extension = detectExtension(bytes).orElseThrow();

        if (!extension.equals(WEBP)) {
            ImageUploadValidator.decode(bytes);
        }

        return storeBytes(bytes, owner, "sync-covers", extension);
    }

    private String storeProfile(byte[] upload, long owner, String directory) {
        int edge = switch (directory) {
            case "avatars" -> 400;
            case "banners" -> 1500;
            default -> throw new IllegalArgumentException("Unknown profile directory");
        };

        return storeBytes(encode(upload, edge).jpeg(), owner, directory, "clean.jpg");
    }

    /** Re-encode a legacy local upload only once. External pictures and already converted files are never migrated. */
    public Optional<String> cleanProfile(String url, long owner, String directory, int maximumMegabytes) {
        if (!url.startsWith(PUBLIC_PREFIX + directory + "/") || url.endsWith(".clean.jpg")) return Optional.empty();

        Path file = fileOf(url).orElseThrow();

        if (!root.resolve(directory).equals(file.getParent()) || Files.isSymbolicLink(file)) {
            throw new IllegalArgumentException("Invalid profile path");
        }

        try {
            if (Files.size(file) > BYTES_PER_MEGABYTE * maximumMegabytes) throw new ApiException(Platform.IMAGE_TOO_LARGE);

            byte[] bytes = Files.readAllBytes(file);

            if (detectExtension(bytes).isEmpty()) throw new ApiException(Platform.UPLOAD_UNSUPPORTED_FORMAT);

            String replacement = storeProfile(bytes, owner, directory);
            ImageUploadValidator.decode(Files.readAllBytes(fileOf(replacement).orElseThrow()));

            return Optional.of(replacement);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /**
     * Reads an uploaded image within its size limit and writes it again as a JPEG of at most {@link #LONG_EDGE} pixels
     * on its long edge, which leaves every metadata behind, location included, and measures its average colour for the
     * placeholder a client draws first. The caller stores it with {@link #storeBytes}.
     *
     * @throws ApiException for a missing, oversized, unsupported or unreadable image
     */
    public EncodedImage readEncodedImage(MultipartFile file, int maximumMegabytes) {
        return encode(readImage(file, maximumMegabytes));
    }

    private byte[] readImage(MultipartFile file, int maximumMegabytes) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(Platform.UPLOAD_MISSING);
        }

        if (file.getSize() > maximumMegabytes * BYTES_PER_MEGABYTE) {
            throw new ApiException(Platform.UPLOAD_TOO_LARGE, Map.of("maxMegabytes", maximumMegabytes));
        }

        byte[] bytes = read(file);

        if (detectExtension(bytes).isEmpty()) {
            throw new ApiException(Platform.UPLOAD_UNSUPPORTED_FORMAT);
        }

        return bytes;
    }

    /**
     * Stores bytes the caller produced, such as a re-encoded image, and returns their public path. When the transaction
     * that stores the path rolls back, the file goes with it.
     */
    public String storeBytes(byte[] bytes, Long ownerId, String directory, String extension) {
        String fileName = FILE_NAME.formatted(ownerId, UUID.randomUUID(), extension);
        Path file = write(root.resolve(directory), fileName, bytes);
        UploadCleanupListener.afterRollback(() -> UploadCleanupListener.deleteQuietly(file));

        return PUBLIC_PREFIX + directory + "/" + fileName;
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

    private static byte[] read(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read the uploaded file", exception);
        }
    }

    private static Path write(Path directory, String fileName, byte[] bytes) {
        try {
            Files.createDirectories(directory);

            return Files.write(directory.resolve(fileName), bytes);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not write the uploaded file", exception);
        }
    }

    private static Optional<String> detectExtension(byte[] bytes) {
        return FORMATS.stream()
                .filter(format -> format.matches(bytes))
                .map(ImageFormat::extension)
                .findFirst();
    }

    /** Apply the same metadata removal to legacy report attachments. */
    public byte[] evidence(Path file) throws IOException {
        if (!file.normalize().startsWith(root) || Files.isSymbolicLink(file) || Files.size(file) > 16 * BYTES_PER_MEGABYTE) {
            throw new ApiException(Platform.IMAGE_UNREADABLE);
        }

        return encode(Files.readAllBytes(file)).jpeg();
    }

    static EncodedImage encode(byte[] upload) {
        return encode(upload, LONG_EDGE);
    }

    static EncodedImage encode(byte[] upload, int edge) {
        BufferedImage source = ImageUploadValidator.decode(upload);
        double scale = Math.min(1d, (double) edge / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage flat = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D canvas = flat.createGraphics();
        canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        canvas.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        canvas.drawImage(source, 0, 0, width, height, Color.WHITE, null);
        canvas.dispose();

        return new EncodedImage(jpeg(flat), width, height, average(flat));
    }

    private static byte[] jpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        var bytes = new ByteArrayOutputStream();

        try (var output = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality(QUALITY);
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), parameters);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } finally {
            writer.dispose();
        }

        return bytes.toByteArray();
    }

    /** The mean of a coarse grid of pixels, as an opaque ARGB colour. */
    static int average(BufferedImage image) {
        int step = Math.max(1, Math.max(image.getWidth(), image.getHeight()) / 32);
        long red = 0;
        long green = 0;
        long blue = 0;
        long count = 0;

        for (int y = 0; y < image.getHeight(); y += step) {
            for (int x = 0; x < image.getWidth(); x += step) {
                int pixel = image.getRGB(x, y);
                red += (pixel >> 16) & 0xFF;
                green += (pixel >> 8) & 0xFF;
                blue += pixel & 0xFF;
                count++;
            }
        }

        return 0xFF000000 | (int) (red / count) << 16 | (int) (green / count) << 8 | (int) (blue / count);
    }

    /** A re-encoded image: its JPEG bytes, its size in pixels and its average colour, as an opaque ARGB value. */
    public static final class EncodedImage {

        private final byte[] jpeg;
        private final int width;
        private final int height;
        private final int colour;

        EncodedImage(byte[] jpeg, int width, int height, int colour) {
            this.jpeg = jpeg;
            this.width = width;
            this.height = height;
            this.colour = colour;
        }

        public byte[] jpeg() {
            return jpeg;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        public int colour() {
            return colour;
        }
    }

    private record ImageFormat(String extension, List<Signature> signatures) {

        boolean matches(byte[] bytes) {
            return signatures.stream().allMatch(signature -> signature.matches(bytes));
        }
    }

    private record Signature(int offset, String hex) {

        boolean matches(byte[] bytes) {
            byte[] expected = HexFormat.of().parseHex(hex);
            int end = offset + expected.length;

            return bytes.length >= end && Arrays.equals(bytes, offset, end, expected, 0, expected.length);
        }
    }
}
