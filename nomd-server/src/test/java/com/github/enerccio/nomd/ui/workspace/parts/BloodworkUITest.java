package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.LabCategory;
import com.github.enerccio.nomd.domain.model.LabResult;
import com.github.enerccio.nomd.domain.model.OwnLabMarker;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.service.LabReportService;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.UI;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Blood tests: a report typed in (a marker of the catalog and a new one of the user's), its history and range, the
 * user's markers, and a report read from a lab's PDF by the language model.
 */
class BloodworkUITest extends PlatformUITestBase {

    @Autowired
    private LabReportService labReportService;

    @Autowired
    private AIService aiService;

    private static LabReport report(LocalDate day, LabResult... results) {
        LabReport report = new LabReport();
        report.setDay(day);
        report.setResults(List.of(results));
        return report;
    }

    @Test
    void aReportTypedInIsListedAndItsMarkerGraphed() throws Exception {
        login();
        BloodworkPart part = new BloodworkPart(null);
        UI.getCurrent().add(part.create());
        assertThat(part.reportsForTest()).isEmpty();
        assertThat(part.plottedForTest()).isNull();

        // without a day nothing is saved
        part.editForTest(new LabReport());
        part.saveForTest(null, "ferritin", "45");
        assertThat(part.reportsForTest()).isEmpty();

        part.saveForTest(LocalDate.of(2026, 2, 1), "ferritin", "45,5");
        assertThat(part.reportsForTest()).singleElement().satisfies(saved -> {
            assertThat(saved.getDay()).isEqualTo(LocalDate.of(2026, 2, 1));
            assertThat(saved.getResults()).singleElement().satisfies(result -> {
                assertThat(result.marker()).isEqualTo("ferritin");
                assertThat(result.value()).isEqualTo(45.5);
                // the catalog's usual unit filled the empty field
                assertThat(result.unit()).isEqualTo("µg/L");
            });
        });
        assertThat(part.plottedForTest()).isEqualTo("ferritin");

        // a name nomd does not know becomes a marker of the user's
        part.editForTest(new LabReport());
        part.saveForTest(LocalDate.of(2026, 3, 1), "Omega-3 index", "7.1");
        assertThat(part.reportsForTest()).hasSize(2);
        assertThat(part.reportsForTest().getFirst().getDay()).isEqualTo(LocalDate.of(2026, 3, 1));
        OwnLabMarker own = labReportService.ownMarkers().getFirst();
        assertThat(own.name()).isEqualTo("Omega-3 index");
        assertThat(own.code()).startsWith(OwnLabMarker.PREFIX);
        assertThat(part.reportsForTest().getFirst().getResults().getFirst().marker()).isEqualTo(own.code());
    }

    @Test
    void filesAddedInTheEditorAreKeptWithTheReportAndRemoved() throws Exception {
        login();
        BloodworkPart part = new BloodworkPart(null);
        UI.getCurrent().add(part.create());
        part.editForTest(new LabReport());
        part.addFileForTest("page 1.png", png());
        part.addFileForTest("report.pdf", pdf("S_Natrium 143 mmol/l"));
        // neither a PDF nor a picture: refused
        part.addFileForTest("notes.txt", "not a picture".getBytes());
        part.saveForTest(LocalDate.of(2026, 6, 1), "sodium", "143");

        LabReport saved = part.editedForTest();
        assertThat(saved.getId()).isNotNull();
        assertThat(labReportService.files(saved)).extracting(Resource::getMimeType)
                .containsExactly("image/jpeg", "application/pdf");

        String first = saved.getFiles().getFirst();
        LabReport less = labReportService.removeFile(saved, first);
        assertThat(less.getFiles()).doesNotContain(first).hasSize(1);
        assertThat(labReportService.files(labReportService.reports().getFirst())).hasSize(1);
    }

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void resultsKeepTheirRangeAndTheHistoryIsInOrder() throws Exception {
        login();
        labReportService.saveReport(report(LocalDate.of(2026, 5, 1),
                new LabResult("mcv", "B_MCV", 79.8, null, "fL", 82.0, 98.0),
                new LabResult("sodium", null, null, null, "mmol/L", 136.0, 145.0)));
        labReportService.saveReport(report(LocalDate.of(2026, 1, 1),
                new LabResult("mcv", null, 84.0, null, "fL", 82.0, 98.0)));

        List<LabReportService.Point> history = labReportService.history("mcv");
        assertThat(history).extracting(LabReportService.Point::day)
                .containsExactly(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 5, 1));
        assertThat(history.getLast().result().flag()).isEqualTo(LabResult.Flag.LOW);
        assertThat(history.getFirst().result().flag()).isEqualTo(LabResult.Flag.NORMAL);
        // a result without a value or a text is left out
        assertThat(labReportService.reports().getFirst().getResults()).hasSize(1);
        assertThat(labReportService.measuredMarkers()).containsExactly("mcv");

        assertThatThrownBy(() -> labReportService.saveReport(report(LocalDate.of(2026, 1, 2),
                new LabResult("no_such_marker", null, 1.0, null, null, null, null))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> labReportService.saveReport(report(null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ownMarkersAreRenamedAndRemovedWhenUnused() throws Exception {
        login();
        OwnLabMarker index = labReportService.addMarker("Omega-3 index", "%", LabCategory.LIPIDS);
        assertThat(labReportService.addMarker("omega-3 INDEX", null, null)).isEqualTo(index);
        OwnLabMarker renamed = labReportService.changeMarker(new OwnLabMarker(index.code(), "O3 index", "%",
                LabCategory.LIPIDS));
        assertThat(labReportService.marker(index.code()).own()).isEqualTo(renamed);

        labReportService.saveReport(report(LocalDate.of(2026, 4, 1),
                new LabResult(index.code(), null, 6.0, null, "%", 8.0, null)));
        assertThatThrownBy(() -> labReportService.removeMarker(index.code()))
                .isInstanceOf(IllegalStateException.class);
        labReportService.delete(labReportService.reports().getFirst(), false);
        labReportService.removeMarker(index.code());
        assertThat(labReportService.ownMarkers()).isEmpty();
    }

    @Test
    void theModelFillsAReportFromAPdfForTheUserToSave() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(false);
        aiService.save(ai);
        llm.enqueue(MockLLMResponse.toolCall("fill_report", """
                        {"day": "2026-04-22", "time": "7:15", "lab": "Town lab", "results": [
                          {"marker": "sodium", "name": "S_Natrium", "value": 143, "unit": "mmol/l", "low": 137, "high": 145},
                          {"marker": "mcv", "name": "B_MCV", "value": 79.8, "unit": "fl", "low": 82, "high": 98},
                          {"name": "S_Made-up marker", "value": 3.2, "unit": "U/l"},
                          {"marker": "nonsense", "name": "S_Other", "text": "negative"}
                        ]}"""),
                MockLLMResponse.text("Filled 4 results."));
        record Filled(LabReport report, List<LabReportService.NewFile> files) {
        }
        AtomicReference<Filled> filled = new AtomicReference<>();
        BloodworkFilesDialog dialog = new BloodworkFilesDialog((report, files) -> filled.set(new Filled(report,
                files)));
        dialog.open();

        dialog.readForTest(Map.of("report.pdf", pdf("S_Natrium 143 mmol/l 137 - 145")), "");
        for (int i = 0; i < 2000 && dialog.isWorking(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        MockVaadin.clientRoundtrip();

        LabReport report = filled.get().report();
        assertThat(report).isNotNull();
        assertThat(report.getId()).isNull();
        assertThat(report.getDay()).isEqualTo(LocalDate.of(2026, 4, 22));
        assertThat(report.getTime()).hasToString("07:15");
        assertThat(report.getResults()).extracting(LabResult::marker)
                .containsExactly("sodium", "mcv", null, null);
        assertThat(report.getResults().get(1).outOfRange()).isTrue();
        assertThat(report.getResults().get(3).text()).isEqualTo("negative");
        String request = llm.getCompletionRequests().getFirst().getRawBody();
        assertThat(request).contains("fill_report").contains("S_Natrium 143").contains("transferrin_saturation");
        assertThat(dialog.isOpened()).isFalse();
        // nothing is saved until the user saves it
        assertThat(labReportService.reports()).isEmpty();

        // the PDF read comes along, to be kept with the report
        assertThat(filled.get().files()).extracting(LabReportService.NewFile::name).containsExactly("report.pdf");

        // saved, the tests without a marker become the user's own markers, and the PDF is kept
        LabReport saved = labReportService.saveReport(report, filled.get().files());
        assertThat(labReportService.files(saved)).singleElement().satisfies(file -> {
            assertThat(file.getOriginalName()).isEqualTo("report.pdf");
            assertThat(file.getMimeType()).isEqualTo("application/pdf");
        });
        assertThat(saved.getResults()).allSatisfy(result -> assertThat(result.marker()).isNotNull());
        assertThat(labReportService.ownMarkers()).extracting(OwnLabMarker::name)
                .containsExactly("S_Made-up marker", "S_Other");
    }

    private static byte[] pdf(String line) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700);
                content.showText(line);
                content.newLineAtOffset(0, -20);
                content.showText("Blood test report of a made-up patient, collected 2026-04-22");
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}
