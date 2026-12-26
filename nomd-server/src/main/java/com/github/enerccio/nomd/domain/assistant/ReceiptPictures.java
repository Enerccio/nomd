package com.github.enerccio.nomd.domain.assistant;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Pictures of receipts are long and narrow (a screenshot of a shop's app above all): scaled as other photos their text could
 * not be read, so they are kept by their width and given to the model in pieces that overlap.
 */
public final class ReceiptPictures {

    /** The longest shorter side kept. */
    public static final int MAX_WIDTH = 1176;
    /** The longest side of a piece the model gets. */
    public static final int PIECE = 1568;
    /** How much of a piece is on the next one too, so that no line is cut in both. */
    private static final int OVERLAP = 160;
    /** The most pieces of one picture. */
    private static final int MAX_PIECES = 12;

    private ReceiptPictures() {
    }

    /** The longest side to scale a picture of this size to. */
    public static int longestSide(int width, int height) {
        int longer = Math.max(width, height);
        int shorter = Math.max(1, Math.min(width, height));
        double ratio = Math.min(1, (double) MAX_WIDTH / shorter);
        return (int) Math.min(Math.round(longer * ratio), (long) (PIECE - OVERLAP) * MAX_PIECES + OVERLAP);
    }

    /** The picture as it is, or its pieces from top to bottom (left to right of a wide one). */
    public static List<byte[]> pieces(byte[] picture) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(picture));
        if (image == null) {
            throw new IOException("Not an image");
        }
        boolean tall = image.getHeight() >= image.getWidth();
        int length = tall ? image.getHeight() : image.getWidth();
        if (length <= PIECE) {
            return List.of(picture);
        }
        List<byte[]> pieces = new ArrayList<>();
        for (int from = 0; ; from += PIECE - OVERLAP) {
            int size = Math.min(PIECE, length - from);
            BufferedImage piece = new BufferedImage(tall ? image.getWidth() : size, tall ? size : image.getHeight(),
                    BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = piece.createGraphics();
            graphics.drawImage(image, tall ? 0 : -from, tall ? -from : 0, Color.WHITE, null);
            graphics.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(piece, "jpg", out);
            pieces.add(out.toByteArray());
            if (from + size >= length) {
                return pieces;
            }
        }
    }
}
