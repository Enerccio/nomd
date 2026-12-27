package com.github.enerccio.nomd.ui.workspace.parts.admin;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.service.WebSearchService;
import com.github.enerccio.nomd.domain.web.SearchSource;
import com.github.enerccio.nomd.domain.web.SearchSourceType;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The administrators' page of the web search keeps the sources and the limits. */
class WebSearchPanelTest extends PlatformUITestBase {

    @Autowired
    private WebSearchService webSearchService;

    @Test
    void thePageKeepsTheSourcesAndTheLimits() throws Exception {
        loginAdmin();
        WebSearchPanel panel = new WebSearchPanel();
        UI.getCurrent().add(panel.create());
        // the settings are the application's: another test may have left its sources there
        panel.getSources().clear();
        panel.getSources().add(new SearchSource("dd", "DuckDuckGo", SearchSourceType.DDGS, true, false, null, null,
                List.of(), null));
        panel.getMaxSearches().setValue(4);
        panel.saveNow();

        WebSearchService.Options options = webSearchService.options();
        assertThat(options.search().sources()).extracting(SearchSource::name).containsExactly("DuckDuckGo");
        assertThat(options.search().maxSearches()).isEqualTo(4);
        assertThat(webSearchService.searchable()).isTrue();
        assertThat(webSearchService.sourceNames()).containsExactly("DuckDuckGo");
    }
}
