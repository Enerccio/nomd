package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.permissions.PermissionType;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.model.impl.settings.NomdAppSettings;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.WebSearchService;
import com.github.enerccio.nomd.domain.web.PageConfig;
import com.github.enerccio.nomd.domain.web.PageSourceType;
import com.github.enerccio.nomd.domain.web.SearchSource;
import com.github.enerccio.nomd.domain.web.SearchSourceType;
import com.github.enerccio.nomd.domain.web.WebSearchConfig;
import com.sun.net.httpserver.HttpServer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The web search of the language models: the administrators' options with their secrets encrypted, the permission, and
 * a model that calls web_search and waits while the model for the web searches (a fake SearXNG) and reads a PDF.
 */
class WebSearchTest extends PlatformUITestBase {

    @Autowired
    private WebSearchService webSearchService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private SettingService settingService;

    private HttpServer server;
    private String base;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/search", exchange -> {
            String json = "{\"results\": [{\"title\": \"Oat drink, calcium\", \"url\": \"" + base + "/label.pdf\", "
                    + "\"content\": \"The label of an oat drink\"}]}";
            send(exchange, "application/json", json.getBytes(StandardCharsets.UTF_8));
        });
        server.createContext("/label.pdf", exchange -> {
            try {
                send(exchange, "application/pdf", pdf("Calcium 120 mg per 100 ml"));
            } catch (Exception e) {
                throw new java.io.IOException(e);
            }
        });
        // a crawl4ai proxy that gives no text, as for a page built by JavaScript or a PDF
        server.createContext("/crawl", exchange -> send(exchange, "application/json",
                "{\"content\": \"\"}".getBytes(StandardCharsets.UTF_8)));
        server.createContext("/long.pdf", exchange -> {
            try {
                send(exchange, "application/pdf", longPdf());
            } catch (Exception e) {
                throw new java.io.IOException(e);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private static void send(com.sun.net.httpserver.HttpExchange exchange, String type, byte[] body) throws java.io.IOException {
        exchange.getResponseHeaders().add("Content-Type", type);
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static byte[] pdf(String text) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(72, 700);
                content.showText(text);
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    /** Forty pages of allergens, then the values of the sandwich on the last one. */
    private static byte[] longPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int number = 1; number <= 40; number++) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                    content.setLeading(12);
                    content.newLineAtOffset(40, 740);
                    for (int line = 0; line < 55; line++) {
                        content.showText(number == 40 && line == 30 ? "Crispy Sandwich 250 g 690 kcal fat 35 g"
                                : "Allergens of product " + number + "-" + line + ": gluten, milk, egg, mustard");
                        content.newLine();
                    }
                    content.endText();
                }
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void aPdfIsReadByTheServerWithACrawlReaderAndFoundInPastTheCut() throws Exception {
        loginAdmin();
        webSearchService.save(new WebSearchConfig(List.of(searxng()), null, 0, 0, null, false, null, false, 3, 3),
                new PageConfig(PageSourceType.CRAWL4AI_PROXY, base + "/crawl", false, null, 0, 0, true), Map.of());
        String start = webSearchService.page(base + "/long.pdf", null, null);
        assertThat(start).contains("A PDF document").contains("Allergens of product 1-0")
                .doesNotContain("690 kcal").contains("[Part 1 of ").contains("read_page with part 2");
        int parts = Integer.parseInt(start.replaceAll("(?s).*\\[Part 1 of (\\d+) .*", "$1"));
        StringBuilder all = new StringBuilder();
        for (int part = 1; part <= parts; part++) {
            all.append(webSearchService.page(base + "/long.pdf", null, part));
        }
        assertThat(all.toString()).contains("690 kcal").contains("Allergens of product 40-54").endsWith("[The end of the page.]");
        assertThat(webSearchService.page(base + "/long.pdf", null, parts + 1)).contains("there is no part");
        String found = webSearchService.page(base + "/long.pdf", "crispy sandwich", null);
        assertThat(found).contains("Crispy Sandwich 250 g 690 kcal").contains("1 matching line");
        assertThat(webSearchService.page(base + "/label.pdf?download=1", null, null)).contains("Calcium 120 mg");
    }

    private SearchSource searxng() {
        return new SearchSource("sx", "Local SearXNG", SearchSourceType.SEARXNG, true, false, base, null, List.of(), null);
    }

    /** An administrator sets up the fake SearXNG and direct page reading that may reach this machine. */
    private void setUp(Map<String, String> secrets) throws Exception {
        WebSearchConfig search = new WebSearchConfig(List.of(searxng()), null, 0, 0, null, false, null, false, 3, 3);
        PageConfig pages = new PageConfig(PageSourceType.DIRECT, null, false, null, 0, 0, true);
        webSearchService.save(search, pages, secrets);
    }

    @Test
    void theSecretsAreEncryptedAndOnlyTheirNamesAreShown() throws Exception {
        loginAdmin();
        setUp(Map.of("source:sx", "the-key-1", WebSearchService.PROXY_SECRET, "user:secret-2"));
        WebSearchService.Options options = webSearchService.options();
        assertThat(options.secrets()).containsExactly("proxy", "source:sx");
        assertThat(options.search().sources()).extracting(SearchSource::name).containsExactly("Local SearXNG");
        String stored = settingService.getOrCreateApp(NomdAppSettings.class).getWebSecrets();
        assertThat(stored).doesNotContain("the-key-1").doesNotContain("secret-2");

        // a source taken out takes its key along; a blank value removes a secret, a missing one stays
        webSearchService.save(new WebSearchConfig(List.of(), null, 0, 0, null, false, null, false, 0, 0),
                options.pages(), Map.of());
        assertThat(webSearchService.options().secrets()).containsExactly("proxy");
        webSearchService.save(options.search(), options.pages(), Map.of(WebSearchService.PROXY_SECRET, ""));
        assertThat(webSearchService.options().secrets()).isEmpty();
    }

    @Test
    void onlyAdministratorsAndUsersWithThePermissionMayUseTheWeb() throws Exception {
        loginAdmin();
        assertThat(webSearchService.allowed()).isTrue();
        User user = login();
        assertThat(webSearchService.allowed()).isFalse();
        assertThatThrownBy(() -> webSearchService.options()).isInstanceOf(Exception.class);
        setPermission(user, PermissionType.WEB_SEARCH, true);
        assertThat(webSearchService.allowed()).isTrue();
    }

    @Test
    void theModelWaitsWhileTheModelForTheWebSearchesAndReadsAPdf() throws Exception {
        loginAdmin();
        setUp(Map.of());
        assertThat(webSearchService.search("oat drink calcium", null)).contains("Oat drink, calcium");

        User user = login();
        setPermission(user, PermissionType.WEB_SEARCH, true);
        AI ai = createAI();
        AI web = createAI();
        webSearchService.setModel(web);
        assertThat(webSearchService.model(ai).getId()).isEqualTo(web.getId());

        llm.enqueue(MockLLMResponse.toolCall("web_search", "{\"question\": \"Calcium of the oat drink per 100 ml?\"}"),
                MockLLMResponse.toolCall("search", "{\"query\": \"oat drink calcium\"}"),
                MockLLMResponse.toolCall("read_page", "{\"url\": \"" + base + "/label.pdf\"}"),
                MockLLMResponse.text("120 mg per 100 ml (" + base + "/label.pdf)"),
                MockLLMResponse.text("It has 120 mg of calcium per 100 ml."));
        LLMChatMessage question = LLMChatMessage.of(LLMRole.USER, "How much calcium is in my oat drink?");
        assistantService.foodsFromPhotos(ai, List.of(question), (n, a) -> { }, () -> false);

        List<MockLLMRequest> requests = llm.getCompletionRequests();
        assertThat(requests).hasSize(5);
        assertThat(requests.get(0).getBody().toString()).contains("web_search");
        // the model for the web: its own prompt, the question, search and read_page
        assertThat(requests.get(1).getMessages("system").getFirst()).contains("You look something up on the web");
        assertThat(requests.get(1).getMessages("user").getLast()).contains("Calcium of the oat drink");
        assertThat(requests.get(2).getMessages("tool").getLast()).contains("Oat drink, calcium");
        assertThat(requests.get(3).getMessages("tool").getLast()).contains("Calcium 120 mg per 100 ml");
        // its answer is what web_search gives the waiting model
        assertThat(requests.get(4).getMessages("tool").getLast()).contains("120 mg per 100 ml");

        // without the permission the tool is not offered
        setPermission(user, PermissionType.WEB_SEARCH, false);
        llm.reset();
        llm.enqueue(MockLLMResponse.text("I can't look it up."));
        assistantService.foodsFromPhotos(ai, List.of(question), (n, a) -> { }, () -> false);
        assertThat(llm.getCompletionRequests().getFirst().getBody().toString()).doesNotContain("web_search");
    }
}
