package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class TribeLogoImagesTest {
    static byte[] image(String format, int width, int height) throws Exception {
        var output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, output));
        return output.toByteArray();
    }

    @Test
    void convertsAllowedFormatsToPng() throws Exception {
        for (String format : new String[]{"png", "jpeg", "gif"}) {
            byte[] png = TribeLogoImages.validatedPng(image(format, 300, 200));
            assertEquals((byte) 0x89, png[0]);
            var decoded = ImageIO.read(new ByteArrayInputStream(png));
            assertEquals(300, decoded.getWidth());
            assertEquals(200, decoded.getHeight());
            assertTrue(png.length <= TribeLogoImages.MAX_BYTES);
        }
    }

    @Test
    void rejectsInvalidFilesAndDimensions() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> TribeLogoImages.validatedPng(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> TribeLogoImages.validatedPng(new byte[TribeLogoImages.MAX_BYTES + 1]));
        assertThrows(IllegalArgumentException.class, () -> TribeLogoImages.validatedPng("<svg/>".getBytes(StandardCharsets.UTF_8)));
        byte[] oversized = image("png", 301, 200);
        assertThrows(IllegalArgumentException.class, () -> TribeLogoImages.validatedPng(oversized));
        byte[] oversizedHeight = image("png", 300, 201);
        assertThrows(IllegalArgumentException.class, () -> TribeLogoImages.validatedPng(oversizedHeight));
        byte[] bmp = image("bmp", 20, 20);
        assertThrows(IllegalArgumentException.class, () -> TribeLogoImages.validatedPng(bmp));
    }
}
