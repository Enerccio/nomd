package com.github.enerccio.nomd.ui.workspace.parts.admin;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.WebSearchService;
import com.github.enerccio.nomd.domain.web.SearchResult;
import com.github.enerccio.nomd.domain.web.SearchSource;
import com.github.enerccio.nomd.domain.web.SearchSourceType;
import com.github.enerccio.nomd.domain.web.WebException;
import com.github.enerccio.nomd.domain.web.WebSearchConfig;
import com.github.enerccio.nomd.loc.NM_L;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * One search source of the web search: its kind, address, API key, the sites it is limited to, and a test that
 * searches with it as it is now (not saved yet). The key is never shown: a saved one is only said to be there; typing
 * replaces it.
 */
@Configurable
public class WebSourceDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private WebSearchService webSearchService;

    private final SearchSource source;
    private final boolean keySaved;
    private final Supplier<WebSearchConfig> options;
    private final Supplier<String> proxyAuth;
    private final BiConsumer<SearchSource, String> onSave;

    private TextField name;
    private Select<SearchSourceType> type;
    private Checkbox enabled;
    private TextField url;
    private PasswordField key;
    private Checkbox removeKey;
    private TextField engineId;
    private TextArea sites;
    private TextField query;
    private Span result;

    /**
     * @param source    the source to edit, null for a new one
     * @param keySaved  whether the source has a key saved
     * @param options   the options of the page as they are now (the timeout, the proxy...), for the test
     * @param proxyAuth the proxy login typed on the page, blank for none (the saved one is used then)
     * @param onSave    the source, and the change of its key: null keeps it, blank removes it, else the new one
     */
    public WebSourceDialog(SearchSource source, boolean keySaved, Supplier<WebSearchConfig> options,
                           Supplier<String> proxyAuth, BiConsumer<SearchSource, String> onSave) {
        this.source = source;
        this.keySaved = keySaved;
        this.options = options;
        this.proxyAuth = proxyAuth;
        this.onSave = onSave;
    }

    /** Builds the content; call before {@link #open()}. */
    public void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_SOURCE));
        setWidth("min(44em, 95vw)");
        setCloseOnOutsideClick(false);

        name = new TextField(loc.getValue(L.LABEL_NAME));
        name.setValue(source == null ? "" : StringUtils.defaultString(source.name()));
        type = new Select<>();
        type.setLabel(loc.getValue(L.LABEL_TYPE));
        type.setItems(SearchSourceType.values());
        type.setItemLabelGenerator(kind -> label(loc, kind));
        type.setWidth("18rem");
        type.setValue(source == null ? SearchSourceType.DDGS : source.type());
        HorizontalLayout head = new HorizontalLayout(name, type);
        head.setPadding(false);
        head.setWrap(true);

        enabled = new Checkbox(loc.getValue(NM_L.LABEL_SOURCE_ENABLED), source == null || source.enabled());
        url = new TextField(loc.getValue(L.LABEL_HTTP_URL));
        url.setValue(source == null ? "" : StringUtils.defaultString(source.url()));
        url.setHelperText(loc.getValue(NM_L.MSG_SOURCE_URL_HINT));
        url.setWidthFull();
        key = new PasswordField(loc.getValue(L.ENUM_API_KEY_KIND_KEY));
        key.setHelperText(keySaved ? loc.getValue(NM_L.MSG_SECRET_SAVED) : null);
        key.setWidthFull();
        // "off" is ignored on a password field: the browser would fill in a saved password, and Save would store it
        key.setAutocomplete(com.vaadin.flow.component.textfield.Autocomplete.NEW_PASSWORD);
        removeKey = new Checkbox(loc.getValue(NM_L.LABEL_SOURCE_REMOVE_KEY));
        engineId = new TextField(loc.getValue(NM_L.LABEL_SOURCE_ENGINE_ID));
        engineId.setValue(source == null ? "" : StringUtils.defaultString(source.engineId()));
        engineId.setWidthFull();
        sites = new TextArea(loc.getValue(NM_L.LABEL_SOURCE_SITES));
        sites.setValue(source == null ? "" : String.join("\n", source.sites()));
        sites.setHelperText(loc.getValue(NM_L.MSG_SOURCE_SITES_HINT));
        sites.setWidthFull();
        sites.setMinRows(2);
        type.addValueChangeListener(e -> kindChanged());

        query = new TextField(loc.getValue(NM_L.LABEL_TEST_QUERY));
        query.setValue("oat drink nutrition facts");
        Button test = new Button(loc.getValue(L.LABEL_TEST_STEP), e -> test());
        HorizontalLayout testRow = new HorizontalLayout(query, test);
        testRow.setPadding(false);
        testRow.setAlignItems(FlexComponent.Alignment.END);
        result = new Span();

        VerticalLayout content = new VerticalLayout(head, enabled, url, key, removeKey, engineId, sites, testRow, result);
        content.setPadding(false);
        add(content);
        kindChanged();

        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        getFooter().add(cancel, save);
        DialogFocus.onOpen(this, name);
        DialogShortcuts.submitWith(save, name, url, engineId, query);
    }

    private void kindChanged() {
        SearchSourceType kind = type.getValue();
        key.setVisible(kind.needsKey());
        removeKey.setVisible(kind.needsKey() && keySaved);
        engineId.setVisible(kind == SearchSourceType.GOOGLE);
        url.setRequired(kind == SearchSourceType.SEARXNG);
    }

    /** The source as typed; its id is the one it had, else a new one. */
    private SearchSource draft() {
        List<String> domains = Arrays.stream(sites.getValue().split("[\\s,]+")).map(String::strip)
                .filter(s -> !s.isEmpty()).toList();
        SearchSourceType kind = type.getValue();
        return new SearchSource(source == null ? "s" + UUID.randomUUID().toString().substring(0, 8) : source.id(),
                StringUtils.defaultIfBlank(name.getValue().strip(), label(loc, kind)), kind, enabled.getValue(), false,
                StringUtils.trimToNull(url.getValue()),
                kind == SearchSourceType.GOOGLE ? StringUtils.trimToNull(engineId.getValue()) : null, domains, null);
    }

    private void test() {
        SearchSource draft = draft();
        long started = System.nanoTime();
        try {
            String typed = draft.type().needsKey() && !key.isEmpty() ? key.getValue() : null;
            SearchResult found = webSearchService.testSearch(options.get(), draft, typed, proxyAuth.get(),
                    StringUtils.defaultIfBlank(query.getValue().strip(), "nutrition"));
            long ms = (System.nanoTime() - started) / 1_000_000;
            String first = found.hits().isEmpty() ? "-" : found.hits().getFirst().title();
            result.setText(String.format(loc.getValue(NM_L.MSG_WEB_TEST_RESULTS), found.hits().size(), ms, first));
            result.removeClassName(CssStyles.TEXT_ERROR);
            result.addClassName(CssStyles.TEXT_SUCCESS);
        } catch (WebException e) {
            result.setText(String.format(loc.getValue(NM_L.MSG_WEB_TEST_FAILED), e.getMessage()));
            result.removeClassName(CssStyles.TEXT_SUCCESS);
            result.addClassName(CssStyles.TEXT_ERROR);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void save() {
        SearchSource draft = draft();
        boolean invalid = false;
        if (draft.type() == SearchSourceType.SEARXNG && draft.url() == null) {
            url.setErrorMessage(loc.getValue(NM_L.ERROR_SOURCE_NEEDS_URL));
            url.setInvalid(true);
            invalid = true;
        }
        boolean hasKey = !key.isEmpty() || (keySaved && !removeKey.getValue());
        if (draft.type().needsKey() && !hasKey) {
            key.setErrorMessage(loc.getValue(NM_L.ERROR_SOURCE_NEEDS_KEY));
            key.setInvalid(true);
            invalid = true;
        }
        if (draft.type() == SearchSourceType.GOOGLE && draft.engineId() == null) {
            engineId.setErrorMessage(loc.getValue(NM_L.ERROR_SOURCE_NEEDS_ENGINE));
            engineId.setInvalid(true);
            invalid = true;
        }
        if (invalid) {
            return;
        }
        String change = !draft.type().needsKey() ? (keySaved ? "" : null)
                : !key.isEmpty() ? key.getValue() : removeKey.getValue() ? "" : null;
        onSave.accept(draft, change);
        close();
    }

    /** The label of a kind of source. */
    public static String label(Localization loc, SearchSourceType kind) {
        return loc.getValue(switch (kind) {
            case DDGS -> NM_L.ENUM_SOURCE_TYPE_DDGS;
            case SEARXNG -> NM_L.ENUM_SOURCE_TYPE_SEARXNG;
            case GOOGLE -> NM_L.ENUM_SOURCE_TYPE_GOOGLE;
            case BRAVE -> NM_L.ENUM_SOURCE_TYPE_BRAVE;
            case TAVILY -> NM_L.ENUM_SOURCE_TYPE_TAVILY;
            case PERPLEXITY -> NM_L.ENUM_SOURCE_TYPE_PERPLEXITY;
        });
    }
}
