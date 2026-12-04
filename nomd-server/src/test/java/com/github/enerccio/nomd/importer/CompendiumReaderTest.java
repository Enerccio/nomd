package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.exercise.Activity;
import com.github.enerccio.nomd.domain.exercise.CompendiumReader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The Compendium's table read from a PDF laid out like the published one (made-up rows). */
class CompendiumReaderTest {

    @TempDir
    Path folder;

    @Test
    void readsRowsWithWrappedDescriptionsAndMissingHeadings() throws Exception {
        Path pdf = folder.resolve("compendium.pdf");
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            try (PDPageContentStream text = new PDPageContentStream(document, page)) {
                line(text, font, 700, "Major Heading", "Activity Code", "MET Value", "Activity Description");
                line(text, font, 680, "Bicycling", "01015", "4.3", "Bicycling, self-selected easy pace");
                line(text, font, 665, "Bicycling", "01017", "9.0", "Bicycling, self-selected vigorous pace");
                // a description too long for its line: above and below the code
                line(text, font, 648, null, null, null, "Rowing, stationary, very vigorous effort, intervals with");
                line(text, font, 642, "Rowing", "15000", "11.0", null);
                line(text, font, 636, null, null, null, "short rests (made up)");
                // no heading of its own: the heading of the code's first two digits
                line(text, font, 618, null, "01020", "6.8", "Bicycling, light effort");
            }
            document.save(pdf.toFile());
        }
        List<Activity> activities = CompendiumReader.read(pdf);
        assertThat(activities).extracting(Activity::code).containsExactly("01015", "01017", "15000", "01020");
        assertThat(activities.get(0)).isEqualTo(new Activity("01015", "Bicycling", 4.3,
                "Bicycling, self-selected easy pace"));
        assertThat(activities.get(2).description())
                .isEqualTo("Rowing, stationary, very vigorous effort, intervals with short rests (made up)");
        assertThat(activities.get(2).met()).isEqualTo(11.0);
        assertThat(activities.get(3).heading()).isEqualTo("Bicycling");
        assertThat(activities.get(0).family()).isEqualTo("Bicycling");
        assertThat(activities.get(0).variant()).isEqualTo("self-selected easy pace");
    }

    @Test
    void refusesWhatIsNotAPdf() throws Exception {
        Path file = folder.resolve("x.pdf");
        Files.writeString(file, "not a pdf");
        assertThatThrownBy(() -> CompendiumReader.read(file)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void netEnergyLeavesOutTheRestingRate() {
        // 8 MET, 70 kg, 30 minutes: 7 × 70 × 0.5
        assertThat(Activity.netEnergy(8, 70, 30)).isEqualTo(245.0);
        assertThat(Activity.netEnergy(0.9, 70, 30)).isZero();
    }

    /** The real file, when given with -Dnomd.compendium=<path> (it is not in the repository). */
    @Test
    void readsThePublishedFile() throws Exception {
        String path = System.getProperty("nomd.compendium");
        assumeTrue(path != null && Files.exists(Path.of(path)));
        List<Activity> activities = CompendiumReader.read(Path.of(path));
        assertThat(activities).hasSizeGreaterThan(1100).allMatch(a -> !a.heading().isEmpty() && a.met() > 0);
    }

    private static void line(PDPageContentStream text, PDType1Font font, float y, String heading, String code,
                             String met, String description) throws Exception {
        cell(text, font, 40, y, heading);
        cell(text, font, 150, y, code);
        cell(text, font, 200, y, met);
        cell(text, font, 250, y, description);
    }

    private static void cell(PDPageContentStream text, PDType1Font font, float x, float y, String value)
            throws Exception {
        if (value == null) {
            return;
        }
        text.beginText();
        text.setFont(font, 8);
        text.newLineAtOffset(x, y);
        text.showText(value);
        text.endText();
    }
}
