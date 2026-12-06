package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A PDF goes to the model as its text, a scan as pictures of its pages; what is kept of it is its name. */
class DocumentsTest {

    @Test
    void aPdfWithTextIsReadAsText() throws Exception {
        byte[] pdf = TestPdfs.text("Item  Serving  Energy  Fat  Carbs  Protein",
                "Big Burger  215 g  540 kcal  28 g  45 g  25 g", "Small fries  80 g  230 kcal  11 g  29 g  3 g");
        assertThat(Documents.isPdf(pdf)).isTrue();
        Documents.Document document = Documents.read("menu.pdf", pdf);
        assertThat(document.scanned()).isFalse();
        assertThat(document.pages()).isEqualTo(1);
        assertThat(document.text()).contains("Big Burger").contains("215 g").contains("Small fries");
        assertThat(document.pictures()).isEmpty();

        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "Add a Big Burger");
        Documents.addTo(message, List.of(document));
        assertThat(message.getContent()).startsWith("Add a Big Burger").contains("<document name=\"menu.pdf\"")
                .contains("540 kcal");
        assertThat(message.getAttachments()).isEmpty();
        assertThat(Documents.withoutTexts(message.getContent())).isEqualTo("Add a Big Burger\n\n[menu.pdf]");
    }

    @Test
    void aScanGoesAsPicturesOfItsPages() throws Exception {
        Documents.Document document = Documents.read("scan.pdf", TestPdfs.scan(Documents.MAX_SCANNED_PAGES + 2));
        assertThat(document.scanned()).isTrue();
        assertThat(document.pages()).isEqualTo(Documents.MAX_SCANNED_PAGES + 2);
        assertThat(document.pictures()).hasSize(Documents.MAX_SCANNED_PAGES);

        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "");
        Documents.addTo(message, List.of(document));
        assertThat(message.getAttachments()).hasSize(Documents.MAX_SCANNED_PAGES)
                .allSatisfy(attachment -> assertThat(Documents.isPage(attachment)).isTrue());
    }

    @Test
    void anythingElseIsNoPdf() {
        assertThat(Documents.isPdf(new byte[]{1, 2, 3, 4, 5})).isFalse();
        assertThatThrownBy(() -> Documents.read("x.pdf", "%PDF-broken".getBytes())).isInstanceOf(IOException.class);
    }
}
