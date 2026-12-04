package com.github.enerccio.nomd.ui.workspace.diary;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Photos made small are turned upright as their EXIF orientation says. */
class PhotoScalingTest {

    /** A landscape JPEG, red on its left half, with an EXIF orientation inserted after its start. */
    private static byte[] jpeg(int orientation) throws Exception {
        BufferedImage image = new BufferedImage(80, 40, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 80; x++) {
            for (int y = 0; y < 40; y++) {
                image.setRGB(x, y, x < 40 ? Color.RED.getRGB() : Color.BLUE.getRGB());
            }
        }
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", plain);
        byte[] body = plain.toByteArray();
        byte[] tiff = {'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0,
                0, 0, 0, 0};
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1});
        int length = 2 + 6 + tiff.length;
        out.write(new byte[]{(byte) (length >> 8), (byte) length, 'E', 'x', 'i', 'f', 0, 0});
        out.write(tiff);
        out.write(body, 2, body.length - 2);
        return out.toByteArray();
    }

    private static BufferedImage read(byte[] data) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(data));
    }

    @Test
    void aPhotoStoredSidewaysComesOutUpright() throws Exception {
        assertThat(PhotoLogDialog.exifOrientation(jpeg(6))).isEqualTo(6);
        BufferedImage turned = read(PhotoLogDialog.scaled(jpeg(6), 1000));
        assertThat(turned.getWidth()).isEqualTo(40);
        assertThat(turned.getHeight()).isEqualTo(80);
        // turned clockwise: the left half (red) is on top
        assertThat(new Color(turned.getRGB(20, 10)).getRed()).isGreaterThan(200);
        assertThat(new Color(turned.getRGB(20, 70)).getBlue()).isGreaterThan(200);

        BufferedImage other = read(PhotoLogDialog.scaled(jpeg(8), 1000));
        assertThat(new Color(other.getRGB(20, 70)).getRed()).isGreaterThan(200);

        BufferedImage upright = read(PhotoLogDialog.scaled(jpeg(1), 40));
        assertThat(upright.getWidth()).isEqualTo(40);
        assertThat(upright.getHeight()).isEqualTo(20);
        assertThat(PhotoLogDialog.exifOrientation(new byte[]{1, 2, 3})).isEqualTo(1);
    }
}
