package com.novelrealm.platform.storage;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.Semaphore;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import org.jspecify.annotations.Nullable;

/** All public JPEGs are drawn on a fresh opaque canvas so the upload's metadata is discarded. */
public final class ImageEncodingService {

    /** The long edge of a re-encoded image, and its JPEG quality. */
    static final int LONG_EDGE = 2048;
    static final float QUALITY = 0.85f;

    /** A picture of fifty million pixels takes 150 MB while it is read, so a burst of them waits its turn, not the heap. */
    private static final Semaphore TURNS = new Semaphore(4, true);

    private ImageEncodingService() {}

    /** Called before the transaction that stores the image: this can last a second, and the connections are few. */
    public static EncodedImage encode(byte[] jpeg, BiConsumer<Integer, Integer> dimensions) {
        return encode(jpeg, dimensions, LONG_EDGE);
    }

    static EncodedImage encode(byte[] upload, int edge) {
        return encode(upload, null, edge);
    }

    private static EncodedImage encode(byte[] upload, @Nullable BiConsumer<Integer, Integer> dimensions, int edge) {
        return withTurn(() -> encode(ImageUploadValidator.decode(upload, dimensions), edge));
    }

    static void checkDecodable(byte[] upload) {
        withTurn(() -> ImageUploadValidator.decode(upload, null));
    }

    private static <T> T withTurn(Supplier<T> work) {
        TURNS.acquireUninterruptibly();

        try {
            return work.get();
        } finally {
            TURNS.release();
        }
    }

    private static EncodedImage encode(BufferedImage source, int edge) {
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
}
