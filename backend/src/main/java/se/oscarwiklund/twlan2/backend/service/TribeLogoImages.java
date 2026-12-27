package se.oscarwiklund.twlan2.backend.service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;

// Never serve the user's original byte stream or trust its filename/MIME type.
public final class TribeLogoImages {
    public static final int MAX_BYTES = 256 * 1024;
    public static final int MAX_WIDTH = 300;
    public static final int MAX_HEIGHT = 200;
    private static final Set<String> FORMATS = Set.of("png", "jpeg", "gif");

    private TribeLogoImages() {}

    public static byte[] validatedPng(byte[] input) {
        if (input == null || input.length == 0 || input.length > MAX_BYTES) {
            throw new IllegalArgumentException("Choose an image no larger than 256 KiB.");
        }
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(input))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("Only PNG, JPEG and GIF images are supported.");
            ImageReader reader = readers.next();
            try {
                if (!FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("Only PNG, JPEG and GIF images are supported.");
                }
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_WIDTH || height > MAX_HEIGHT) {
                    throw new IllegalArgumentException("The logo must be at most 300 x 200 pixels.");
                }
                // Decode only the first frame, strip metadata, and regenerate a trusted PNG.
                BufferedImage decoded = reader.read(0);
                if (decoded == null || decoded.getWidth() != width || decoded.getHeight() != height) {
                    throw new IllegalArgumentException("The image could not be decoded.");
                }
                BufferedImage clean = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = clean.createGraphics();
                try { graphics.drawImage(decoded, 0, 0, null); }
                finally { graphics.dispose(); }
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(clean, "png", output) || output.size() > MAX_BYTES) {
                    throw new IllegalArgumentException("The converted logo is too large.");
                }
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IndexOutOfBoundsException ex) {
            throw new IllegalArgumentException("The image is invalid or damaged.");
        }
    }
}
