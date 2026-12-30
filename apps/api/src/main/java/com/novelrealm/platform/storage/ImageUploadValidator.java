package com.novelrealm.platform.storage;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.jspecify.annotations.Nullable;
import org.springframework.web.multipart.MultipartFile;

import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

public final class ImageUploadValidator {

    static final long BYTES_PER_MEGABYTE = 1024L * 1024;
    private static final String WEBP = "webp";

    /** The first bytes of each format, in hexadecimal: 0x89 then "PNG" for PNG, "RIFF" then "WEBP" at 8 for WebP. */
    private static final List<ImageFormat> FORMATS = List.of(
            new ImageFormat("jpg", List.of(new Signature(0, "FFD8FF"))),
            new ImageFormat("png", List.of(new Signature(0, "89504E470D0A1A0A"))),
            new ImageFormat(WEBP, List.of(new Signature(0, "52494646"), new Signature(8, "57454250"))));

    /** Dimensions are checked before the decoder allocates the pixels. */
    private static final long MAXIMUM_PIXELS = 50_000_000L;

    private ImageUploadValidator() {
    }

    static BufferedImage decode(byte[] upload, @Nullable BiConsumer<Integer, Integer> dimensions) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(upload))) {
            var readers = input == null ? null : ImageIO.getImageReaders(input);

            if (readers == null || !readers.hasNext()) {
                throw new ApiException(Platform.IMAGE_UNREADABLE);
            }

            ImageReader reader = readers.next();

            try {
                reader.setInput(input, true, true);

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                if ((long) width * height > MAXIMUM_PIXELS) {
                    throw new ApiException(Platform.IMAGE_TOO_LARGE);
                }

                if (dimensions != null) {
                    dimensions.accept(width, height);
                }

                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new ApiException(Platform.IMAGE_UNREADABLE);
        }
    }

    /** Check the signature before using the original bytes to identify a retried JPEG upload. */
    public static byte[] readJpeg(MultipartFile file, int maximumMegabytes) {
        var image = read(file, maximumMegabytes);

        if (!image.extension.equals("jpg")) {
            throw new ApiException(Platform.UPLOAD_UNSUPPORTED_FORMAT);
        }

        return image.bytes;
    }

    static Upload read(MultipartFile file, int maximumMegabytes) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(Platform.UPLOAD_MISSING);
        }

        if (file.getSize() > maximumMegabytes * BYTES_PER_MEGABYTE) {
            throw new ApiException(Platform.UPLOAD_TOO_LARGE, Map.of("maxMegabytes", maximumMegabytes));
        }

        byte[] bytes = bytes(file);

        return new Upload(bytes, extension(bytes));
    }

    static final class Upload {
        final byte[] bytes;
        final String extension;

        Upload(byte[] bytes, String extension) {
            this.bytes = bytes;
            this.extension = extension;
        }
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read the uploaded file", exception);
        }
    }

    static String extension(byte[] bytes) {
        return FORMATS.stream()
                .filter(format -> format.matches(bytes))
                .map(ImageFormat::extension)
                .findFirst().orElseThrow(() -> new ApiException(Platform.UPLOAD_UNSUPPORTED_FORMAT));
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
