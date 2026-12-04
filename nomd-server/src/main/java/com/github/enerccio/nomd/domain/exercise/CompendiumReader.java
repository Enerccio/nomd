package com.github.enerccio.nomd.domain.exercise;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the 2024 Adult Compendium of Physical Activities as published (the PDF of pacompendium.com): a table of major
 * heading, activity code, MET value and description. A long description wraps above and below its row, so the text is
 * read with its positions: each row is anchored at its five-digit code, the description's lines go to the nearest
 * anchor of the page, and a row without a heading of its own takes the heading of its code's first two digits.
 */
public final class CompendiumReader {

    /** A line of a row: the heading (may be empty), the code, the MET value, the description (may be empty). */
    private static final Pattern ROW = Pattern.compile("^(.*?)\\s*\\b(\\d{5})\\s+(\\d{1,2}(?:\\.\\d+)?)(?:\\s+(.*))?$");

    /** A run of text on a line, with where it starts. */
    record Cell(String text, float x, float y, float size) {
    }

    /** A row of the table: its code's line and the description's lines around it. */
    private static final class Row {
        final float y;
        final String code;
        final double met;
        final StringBuilder heading = new StringBuilder();
        final List<Cell> description = new ArrayList<>();

        Row(float y, String code, double met) {
            this.y = y;
            this.code = code;
            this.met = met;
        }
    }

    private static final java.util.Set<String> HEADER = java.util.Set.of("Major Heading", "Activity Code", "MET Value",
            "Activity Description");

    private CompendiumReader() {
    }

    /**
     * @throws IllegalArgumentException when the file is not a PDF or holds no activities
     */
    public static List<Activity> read(Path file) throws IOException {
        PDDocument document;
        try {
            document = Loader.loadPDF(file.toFile());
        } catch (IOException e) {
            throw new IllegalArgumentException("not a PDF: " + e.getMessage(), e);
        }
        try (document) {
            List<Activity> activities = new ArrayList<>();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                activities.addAll(readPage(cells(document, page)));
            }
            if (activities.isEmpty()) {
                throw new IllegalArgumentException("no activities in the file");
            }
            return withHeadings(activities);
        }
    }

    /** The page's text as cells: runs of characters on one line, split where the gap is wider than a space. */
    static List<Cell> cells(PDDocument document, int page) throws IOException {
        List<TextPosition> positions = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper() {
            @Override
            protected void writeString(String text, List<TextPosition> textPositions) {
                positions.addAll(textPositions);
            }
        };
        stripper.setSortByPosition(true);
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        stripper.getText(document);
        positions.sort(Comparator.comparingDouble(TextPosition::getYDirAdj).thenComparingDouble(TextPosition::getXDirAdj));
        // lines: characters whose baselines are within a third of the font's size
        List<List<TextPosition>> lines = new ArrayList<>();
        for (TextPosition position : positions) {
            List<TextPosition> last = lines.isEmpty() ? null : lines.getLast();
            if (last != null && Math.abs(last.getFirst().getYDirAdj() - position.getYDirAdj())
                    <= Math.max(1f, position.getFontSizeInPt() / 3f)) {
                last.add(position);
            } else {
                List<TextPosition> line = new ArrayList<>();
                line.add(position);
                lines.add(line);
            }
        }
        List<Cell> cells = new ArrayList<>();
        for (List<TextPosition> line : lines) {
            line.sort(Comparator.comparingDouble(TextPosition::getXDirAdj));
            StringBuilder text = new StringBuilder();
            float start = 0;
            float end = 0;
            float y = line.getFirst().getYDirAdj();
            for (TextPosition position : line) {
                // a no-break space (after the codes of some pages) is a space
                String unicode = position.getUnicode() == null ? null : position.getUnicode().replace('\u00A0', ' ');
                float x = position.getXDirAdj();
                float gap = x - end;
                float size = Math.max(position.getFontSizeInPt(), 4f);
                if (!text.isEmpty() && gap > size * 1.2f) {
                    addCell(cells, text, start, y, size);
                    text.setLength(0);
                }
                if (unicode == null || unicode.isBlank()) {
                    if (!text.isEmpty() && text.charAt(text.length() - 1) != ' ') {
                        text.append(' ');
                    }
                } else {
                    if (text.isEmpty()) {
                        start = x;
                    } else if (gap > size * 0.15f && text.charAt(text.length() - 1) != ' ') {
                        text.append(' ');
                    }
                    text.append(unicode);
                }
                end = Math.max(end, x + position.getWidthDirAdj());
            }
            addCell(cells, text, start, y, Math.max(line.getFirst().getFontSizeInPt(), 4f));
        }
        return cells;
    }

    private static void addCell(List<Cell> cells, StringBuilder text, float x, float y, float size) {
        String value = text.toString().trim();
        if (!value.isEmpty()) {
            cells.add(new Cell(value, x, y, size));
        }
    }

    /** The activities of one page's cells (in reading order). */
    static List<Activity> readPage(List<Cell> cells) {
        // the anchors: a code followed by a MET value on the same line
        Map<Float, List<Cell>> byLine = new LinkedHashMap<>();
        for (Cell cell : cells) {
            byLine.computeIfAbsent(cell.y(), y -> new ArrayList<>()).add(cell);
        }
        List<Row> rows = new ArrayList<>();
        float descriptionX = Float.MAX_VALUE;
        List<Cell> loose = new ArrayList<>();
        for (List<Cell> line : byLine.values()) {
            // the cells of a line may run together ("13000 2.3"), so the row is found in the line's text
            StringBuilder joined = new StringBuilder();
            for (Cell cell : line) {
                joined.append(joined.isEmpty() ? "" : " ").append(cell.text());
            }
            Matcher matcher = ROW.matcher(joined);
            if (!matcher.matches()) {
                loose.addAll(line);
                continue;
            }
            Row row = new Row(line.getFirst().y(), matcher.group(2), Double.parseDouble(matcher.group(3)));
            row.heading.append(matcher.group(1));
            String rest = matcher.group(4) == null ? "" : matcher.group(4).trim();
            if (!rest.isEmpty()) {
                row.description.add(new Cell(rest, Float.MAX_VALUE, row.y, line.getFirst().size()));
                // where the description's column starts: its first cell standing alone
                for (Cell cell : line) {
                    if (rest.startsWith(cell.text()) && !ROW.matcher(cell.text()).matches()) {
                        descriptionX = Math.min(descriptionX, cell.x());
                        break;
                    }
                }
            }
            rows.add(row);
        }
        if (rows.isEmpty()) {
            return List.of();
        }
        // a line without a code: part of a description when it starts in the description's column, else a heading
        // repeated or wrapped, which the code tells anyway
        for (Cell cell : loose) {
            if (cell.x() < descriptionX - 2 || HEADER.contains(cell.text())) {
                continue;
            }
            Row nearest = null;
            for (Row row : rows) {
                if (nearest == null || Math.abs(row.y - cell.y()) < Math.abs(nearest.y - cell.y())) {
                    nearest = row;
                }
            }
            // a wrapped line is next to its row; anything farther (a title, a footnote) is no part of it
            if (Math.abs(nearest.y - cell.y()) <= cell.size() * 1.6f) {
                nearest.description.add(cell);
            }
        }
        List<Activity> activities = new ArrayList<>();
        for (Row row : rows) {
            row.description.sort(Comparator.comparingDouble(Cell::y).thenComparingDouble(Cell::x));
            StringBuilder text = new StringBuilder();
            for (Cell cell : row.description) {
                text.append(text.isEmpty() ? "" : " ").append(cell.text());
            }
            String description = text.toString().replaceAll("\\s+", " ").trim();
            if (!description.isEmpty()) {
                activities.add(new Activity(row.code, row.heading.toString().trim(), row.met, description));
            }
        }
        return activities;
    }

    /** Fills a missing heading from the other activities of the code's first two digits; drops codes read twice. */
    static List<Activity> withHeadings(List<Activity> activities) {
        Map<String, Map<String, Integer>> counts = new HashMap<>();
        for (Activity activity : activities) {
            if (!activity.heading().isEmpty()) {
                counts.computeIfAbsent(activity.code().substring(0, 2), k -> new HashMap<>())
                        .merge(activity.heading(), 1, Integer::sum);
            }
        }
        Map<String, Activity> byCode = new LinkedHashMap<>();
        for (Activity activity : activities) {
            String heading = activity.heading();
            Map<String, Integer> usual = counts.get(activity.code().substring(0, 2));
            if (usual != null) {
                // the usual heading of the code wins over one cut short by a wrap
                heading = usual.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
            }
            byCode.putIfAbsent(activity.code(), new Activity(activity.code(), heading, activity.met(),
                    activity.description()));
        }
        return new ArrayList<>(byCode.values());
    }
}
