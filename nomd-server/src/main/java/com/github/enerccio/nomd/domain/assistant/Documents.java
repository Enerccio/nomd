package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PDFs the user adds to a conversation with the language model beside photos (a restaurant's nutrition table lists
 * every item in one PDF). A PDF goes to the model as its text, read here, so any model takes it; a PDF without text (a
 * scan) goes as pictures of its first pages, which needs a multimodal model.
 */
public final class Documents {

    /** The most text of one document sent; the rest is cut off (and the model told so). */
    public static final int MAX_TEXT = 80_000;
    /** The most pages of a scanned document sent as pictures. */
    public static final int MAX_SCANNED_PAGES = 8;
    /** The longest side of a page's picture. */
    public static final int PAGE_SIDE = 1568;
    /** Fewer letters and digits than this on a page on average: the document is a scan. */
    private static final int MIN_TEXT_PER_PAGE = 20;

    /** What a message of documents alone says to the model. */
    public static final String ONLY = "(A document only: say what it lists.)";
    /** The ending of the name of a scanned page's picture. */
    private static final Pattern PAGE_NAME = Pattern.compile(".* p\\d+\\.jpg$");

    private static final Pattern BLOCK = Pattern.compile("\\n*<document name=\"([^\"]*)\"[^>]*>.*?</document>",
            Pattern.DOTALL);

    /**
     * A document read: its name, its text ({@code null} for a scan) and the pictures of its pages (JPEG, for a scan
     * only).
     */
    public record Document(String name, int pages, String text, List<byte[]> pictures) {

        /** Whether the model has to see the pages (a scan), so it must be multimodal. */
        public boolean scanned() {
            return text == null;
        }
    }

    private Documents() {
    }

    /** Whether the file is a PDF (by its first bytes). */
    public static boolean isPdf(byte[] data) {
        return data != null && data.length > 4 && data[0] == '%' && data[1] == 'P' && data[2] == 'D' && data[3] == 'F';
    }

    /** Reads the PDF: its text, or the pictures of its pages when it has (nearly) no text. */
    public static Document read(String name, byte[] data) throws IOException {
        if (!isPdf(data)) {
            throw new IOException("Not a PDF");
        }
        try (PDDocument document = Loader.loadPDF(data)) {
            int pages = document.getNumberOfPages();
            PDFTextStripper stripper = new PDFTextStripper();
            // the rows of a table stay rows
            stripper.setSortByPosition(true);
            String text = stripper.getText(document).replace("\r", "").replaceAll("[ \\t]+\\n", "\n")
                    .replaceAll("\\n{3,}", "\n\n").strip();
            long letters = text.chars().filter(Character::isLetterOrDigit).count();
            if (pages > 0 && letters >= (long) MIN_TEXT_PER_PAGE * pages) {
                if (text.length() > MAX_TEXT) {
                    text = text.substring(0, MAX_TEXT) + "\n[The rest of the document is cut off.]";
                }
                return new Document(name, pages, text, List.of());
            }
            PDFRenderer renderer = new PDFRenderer(document);
            List<byte[]> pictures = new ArrayList<>();
            for (int i = 0; i < Math.min(pages, MAX_SCANNED_PAGES); i++) {
                pictures.add(jpeg(renderer.renderImageWithDPI(i, 150, ImageType.RGB)));
            }
            return new Document(name, pages, null, pictures);
        }
    }

    /**
     * Adds the documents to the message: the text of each after the message's own text, the pictures of a scan as
     * images.
     */
    public static void addTo(LLMChatMessage message, Collection<Document> documents) {
        StringBuilder content = new StringBuilder(message.getContent() == null ? "" : message.getContent());
        for (Document document : documents) {
            String name = document.name().replace("\"", "'");
            content.append("\n\n<document name=\"").append(name).append("\" pages=\"").append(document.pages())
                    .append("\">\n");
            if (document.scanned()) {
                content.append("[A scan without text: its pages are the pictures ").append(name).append(" p1…p")
                        .append(document.pictures().size()).append(".]");
            } else {
                content.append(document.text());
            }
            content.append("\n</document>");
            for (int i = 0; i < document.pictures().size(); i++) {
                message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg",
                        name + " p" + (i + 1) + ".jpg", document.pictures().get(i)));
            }
        }
        message.setContent(content.toString());
    }

    /** Whether the attachment is the picture of a scanned document's page (not a photo of the user's). */
    public static boolean isPage(LLMAttachment attachment) {
        return attachment.getName() != null && attachment.getName().contains(".pdf p")
                && PAGE_NAME.matcher(attachment.getName()).matches();
    }

    /** The text with each document's text left out, its name in its place: what is kept of a conversation. */
    public static String withoutTexts(String content) {
        if (content == null || !content.contains("<document ")) {
            return content;
        }
        Matcher matcher = BLOCK.matcher(content);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement("\n\n[" + matcher.group(1) + "]"));
        }
        matcher.appendTail(result);
        return result.toString().strip();
    }

    private static byte[] jpeg(BufferedImage page) throws IOException {
        double ratio = Math.min(1, (double) PAGE_SIDE / Math.max(page.getWidth(), page.getHeight()));
        BufferedImage image = page;
        if (ratio < 1) {
            int width = Math.max(1, (int) Math.round(page.getWidth() * ratio));
            int height = Math.max(1, (int) Math.round(page.getHeight() * ratio));
            image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = image.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(page, 0, 0, width, height, null);
            graphics.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }
}
