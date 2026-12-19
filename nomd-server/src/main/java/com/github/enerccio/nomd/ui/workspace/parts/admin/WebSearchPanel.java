package com.github.enerccio.nomd.ui.workspace.parts.admin;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.WebSearchService;
import com.github.enerccio.nomd.domain.web.PageConfig;
import com.github.enerccio.nomd.domain.web.PageSourceType;
import com.github.enerccio.nomd.domain.web.SearchSource;
import com.github.enerccio.nomd.domain.web.WebException;
import com.github.enerccio.nomd.domain.web.WebSearchConfig;
import com.github.enerccio.nomd.loc.NM_L;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The administrators' options of the web search of the language models: the search sources in a grid (in the order
 * they are tried), the options of the searches, and how a page is read. Saved with one button; secrets are never shown,
 * a saved one is only said to be there. Who may use it is the permission Web search of each user.
 */
@Configurable
public class WebSearchPanel {

    @Autowired
    private Localization loc;

    @Autowired
    private WebSearchService webSearchService;

    private final List<SearchSource> sources = new ArrayList<>();
    /** What changes in the secrets on save: the name of the secret and its new value, blank to remove. */
    private final Map<String, String> secretChanges = new LinkedHashMap<>();
    private final Set<String> saved = new HashSet<>();

    private Grid<SearchSource> grid;
    private TextField proxy;
    private PasswordField proxyAuth;
    private IntegerField timeout;
    private IntegerField maxResults;
    private TextField language;
    private Checkbox safeSearch;
    private IntegerField maxSearches;
    private IntegerField maxPages;
    private Select<PageSourceType> pageType;
    private TextField pageUrl;
    private PasswordField pageToken;
    private TextField pageProxy;
    private PasswordField pageProxyAuth;
    private IntegerField pageTimeout;
    private IntegerField pageMaxChars;
    private Checkbox pageAllowPrivate;
    private TextField testUrl;
    private Span testResult;

    /** Builds the component of the panel. */
    public Component create() {
        Span help = new Span(loc.getValue(NM_L.MSG_WEB_SEARCH_ADMIN_HINT));
        help.addClassName(CssStyles.HINT_TEXT);

        Button add = new Button(loc.getValue(NM_L.LABEL_ADD_SOURCE), Solid.PLUS.create(), e -> edit(null));
        add.setThemeName("primary");
        HorizontalLayout sourcesHead = new HorizontalLayout(new H4(loc.getValue(NM_L.LABEL_WEB_SOURCES)), add);
        sourcesHead.setWidthFull();
        sourcesHead.setAlignItems(FlexComponent.Alignment.CENTER);
        sourcesHead.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);

        grid = new Grid<>();
        grid.setAllRowsVisible(true);
        grid.addColumn(SearchSource::name).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1);
        grid.addColumn(source -> WebSourceDialog.label(loc, source.type())).setHeader(loc.getValue(L.LABEL_TYPE))
                .setFlexGrow(1);
        grid.addColumn(source -> StringUtils.defaultIfBlank(String.join(", ", source.sites()),
                StringUtils.defaultString(source.url()))).setHeader(loc.getValue(NM_L.LABEL_SOURCE_WHERE)).setFlexGrow(1);
        grid.addColumn(source -> loc.getValue(source.enabled() ? L.LABEL_YES : L.LABEL_NO))
                .setHeader(loc.getValue(NM_L.LABEL_SOURCE_ENABLED)).setFlexGrow(0).setWidth("110px");
        grid.addComponentColumn(this::actions).setHeader("").setFlexGrow(0).setWidth("240px");
        grid.setEmptyStateText(loc.getValue(NM_L.MSG_NO_WEB_SOURCES));

        FormLayout options = new FormLayout();
        options.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("40em", 2));
        proxy = new TextField(loc.getValue(NM_L.LABEL_WEB_PROXY));
        proxyAuth = secret(NM_L.LABEL_WEB_PROXY_AUTH);
        timeout = number(loc.getValue(L.LABEL_REQUEST_TIMEOUT), 1, 300);
        maxResults = number(loc.getValue(NM_L.LABEL_WEB_MAX_RESULTS), 1, 50);
        language = new TextField(loc.getValue(NM_L.LABEL_WEB_LANGUAGE));
        maxSearches = number(loc.getValue(NM_L.LABEL_WEB_MAX_SEARCHES), 1, 50);
        maxPages = number(loc.getValue(NM_L.LABEL_WEB_MAX_PAGES), 1, 50);
        safeSearch = new Checkbox(loc.getValue(NM_L.LABEL_WEB_SAFE_SEARCH));
        options.add(maxSearches, maxPages, maxResults, language, timeout, safeSearch, proxy, proxyAuth);

        FormLayout pages = new FormLayout();
        pages.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("40em", 2));
        pageType = new Select<>();
        pageType.setLabel(loc.getValue(L.LABEL_TYPE));
        pageType.setItems(PageSourceType.values());
        pageType.setItemLabelGenerator(this::label);
        pageType.addValueChangeListener(e -> pageTypeChanged());
        pageUrl = new TextField(loc.getValue(NM_L.LABEL_PAGE_URL));
        pageToken = secret(NM_L.LABEL_PAGE_TOKEN);
        pageProxy = new TextField(loc.getValue(NM_L.LABEL_WEB_PROXY));
        pageProxyAuth = secret(NM_L.LABEL_WEB_PROXY_AUTH);
        pageTimeout = number(loc.getValue(L.LABEL_REQUEST_TIMEOUT), 1, 300);
        pageMaxChars = number(loc.getValue(NM_L.LABEL_PAGE_MAX_CHARS), 1000, 200_000);
        pageAllowPrivate = new Checkbox(loc.getValue(NM_L.LABEL_PAGE_ALLOW_PRIVATE));
        pageAllowPrivate.setHelperText(loc.getValue(NM_L.MSG_PAGE_ALLOW_PRIVATE_HINT));
        pages.add(pageType, pageUrl, pageToken, pageProxy, pageProxyAuth, pageTimeout, pageMaxChars, pageAllowPrivate);

        testUrl = new TextField(loc.getValue(NM_L.LABEL_TEST_PAGE_URL));
        testUrl.setWidth("28rem");
        Button testPage = new Button(loc.getValue(L.LABEL_TEST_STEP), e -> testPage());
        HorizontalLayout testRow = new HorizontalLayout(testUrl, testPage);
        testRow.setAlignItems(FlexComponent.Alignment.END);
        testRow.setPadding(false);
        testResult = new Span();

        Button save = new Button(loc.getValue(L.LABEL_SAVE), Solid.SAVE.create(), e -> save());
        save.setThemeName("primary");

        VerticalLayout layout = new VerticalLayout(help, sourcesHead, grid, new H4(loc.getValue(NM_L.LABEL_WEB_OPTIONS)),
                options, new H4(loc.getValue(NM_L.LABEL_PAGE_READER)), pages, testRow, testResult, save);
        layout.setWidthFull();
        layout.setPadding(false);
        refresh();
        return layout;
    }

    private PasswordField secret(NM_L label) {
        PasswordField field = new PasswordField(loc.getValue(label));
        // "off" is ignored on a password field: the browser would fill in a saved password, and Save would store it
        field.setAutocomplete(com.vaadin.flow.component.textfield.Autocomplete.NEW_PASSWORD);
        return field;
    }

    private static IntegerField number(String label, int min, int max) {
        IntegerField field = new IntegerField(label);
        field.setMin(min);
        field.setMax(max);
        field.setStepButtonsVisible(true);
        return field;
    }

    private String label(PageSourceType type) {
        return loc.getValue(switch (type) {
            case DIRECT -> NM_L.ENUM_PAGE_TYPE_DIRECT;
            case CRAWL4AI -> NM_L.ENUM_PAGE_TYPE_CRAWL4AI;
            case CRAWL4AI_PROXY -> NM_L.ENUM_PAGE_TYPE_CRAWL4AI_PROXY;
        });
    }

    private void pageTypeChanged() {
        PageSourceType type = pageType.getValue();
        boolean reader = type != null && type != PageSourceType.DIRECT;
        pageUrl.setVisible(reader);
        pageToken.setVisible(reader);
        pageProxy.setVisible(!reader);
        pageProxyAuth.setVisible(!reader);
        pageAllowPrivate.setVisible(!reader);
    }

    /** Shows what is saved (the defaults when nothing is). */
    public void refresh() {
        try {
            WebSearchService.Options stored = webSearchService.options();
            sources.clear();
            sources.addAll(stored.search().sources());
            secretChanges.clear();
            saved.clear();
            saved.addAll(stored.secrets());
            WebSearchConfig config = stored.search();
            proxy.setValue(StringUtils.defaultString(config.proxy()));
            proxyAuth.clear();
            proxyAuth.setHelperText(savedHint(WebSearchService.PROXY_SECRET));
            timeout.setValue(config.timeoutSeconds());
            maxResults.setValue(config.maxResults());
            language.setValue(StringUtils.defaultString(config.language()));
            safeSearch.setValue(config.safeSearch());
            maxSearches.setValue(config.maxSearches());
            maxPages.setValue(config.maxPages());
            PageConfig page = stored.pages();
            pageType.setValue(page.type());
            pageUrl.setValue(StringUtils.defaultString(page.url()));
            pageToken.clear();
            pageToken.setHelperText(savedHint(WebSearchService.TOKEN_SECRET));
            pageProxy.setValue(StringUtils.defaultString(page.proxy()));
            pageProxyAuth.clear();
            pageProxyAuth.setHelperText(savedHint(WebSearchService.PAGE_PROXY_SECRET));
            pageTimeout.setValue(page.timeoutSeconds());
            pageMaxChars.setValue(page.maxChars());
            pageAllowPrivate.setValue(page.allowPrivate());
            pageTypeChanged();
            grid.setItems(sources);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private String savedHint(String secret) {
        return saved.contains(secret) ? loc.getValue(NM_L.MSG_SECRET_SAVED) : null;
    }

    private Component actions(SearchSource source) {
        int index = sources.indexOf(source);
        Button up = new Button(Solid.ARROW_UP.create(), e -> move(source, -1));
        up.setEnabled(index > 0);
        up.setThemeName("tertiary");
        Button down = new Button(Solid.ARROW_DOWN.create(), e -> move(source, 1));
        down.setEnabled(index < sources.size() - 1);
        down.setThemeName("tertiary");
        Button edit = new Button(Solid.PEN.create(), e -> edit(source));
        edit.setTooltipText(loc.getValue(L.LABEL_EDIT));
        Button delete = new Button(Solid.TRASH.create(), e -> {
            sources.remove(source);
            secretChanges.remove(WebSearchConfig.keyName(source));
            grid.setItems(sources);
        });
        delete.setThemeName("error tertiary");
        delete.setTooltipText(loc.getValue(L.LABEL_DELETE));
        return new HorizontalLayout(up, down, edit, delete);
    }

    private void move(SearchSource source, int by) {
        int index = sources.indexOf(source);
        sources.remove(index);
        sources.add(index + by, source);
        grid.setItems(sources);
    }

    private void edit(SearchSource source) {
        String keyName = source == null ? null : WebSearchConfig.keyName(source);
        String pending = keyName == null ? null : secretChanges.get(keyName);
        boolean keySaved = keyName != null && (pending != null ? !pending.isEmpty() : saved.contains(keyName));
        WebSourceDialog dialog = new WebSourceDialog(source, keySaved, this::draft, proxyAuth::getValue,
                (changed, key) -> {
                    int index = source == null ? -1 : sources.indexOf(source);
                    if (index < 0) {
                        sources.add(changed);
                    } else {
                        sources.set(index, changed);
                    }
                    if (key != null) {
                        secretChanges.put(WebSearchConfig.keyName(changed), key);
                    }
                    grid.setItems(sources);
                });
        dialog.create();
        dialog.open();
    }

    private WebSearchConfig draft() {
        return new WebSearchConfig(sources, StringUtils.trimToNull(proxy.getValue()), value(timeout), value(maxResults),
                StringUtils.trimToNull(language.getValue()), safeSearch.getValue(), null, false, value(maxSearches),
                value(maxPages));
    }

    private PageConfig draftPages() {
        return new PageConfig(pageType.getValue(), StringUtils.trimToNull(pageUrl.getValue()), false,
                StringUtils.trimToNull(pageProxy.getValue()), value(pageTimeout), value(pageMaxChars),
                pageAllowPrivate.getValue());
    }

    private static int value(IntegerField field) {
        return field.getValue() == null ? 0 : field.getValue();
    }

    private void save() {
        try {
            Map<String, String> secrets = new LinkedHashMap<>(secretChanges);
            if (!proxyAuth.isEmpty()) {
                secrets.put(WebSearchService.PROXY_SECRET, proxyAuth.getValue());
            } else if (StringUtils.isBlank(proxy.getValue())) {
                secrets.put(WebSearchService.PROXY_SECRET, "");
            }
            if (pageType.getValue() == PageSourceType.DIRECT) {
                secrets.put(WebSearchService.TOKEN_SECRET, "");
                if (!pageProxyAuth.isEmpty()) {
                    secrets.put(WebSearchService.PAGE_PROXY_SECRET, pageProxyAuth.getValue());
                } else if (StringUtils.isBlank(pageProxy.getValue())) {
                    secrets.put(WebSearchService.PAGE_PROXY_SECRET, "");
                }
            } else {
                secrets.put(WebSearchService.PAGE_PROXY_SECRET, "");
                if (!pageToken.isEmpty()) {
                    secrets.put(WebSearchService.TOKEN_SECRET, pageToken.getValue());
                }
            }
            webSearchService.save(draft(), draftPages(), secrets);
            refresh();
            Notification.success(loc.getValue(L.MSG_SETTINGS_SAVED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void testPage() {
        String url = testUrl.getValue().strip();
        if (url.isEmpty()) {
            return;
        }
        long started = System.nanoTime();
        try {
            PageSourceType type = pageType.getValue();
            String typedToken = type != PageSourceType.DIRECT && !pageToken.isEmpty() ? pageToken.getValue() : null;
            String typedProxy = type == PageSourceType.DIRECT && !pageProxyAuth.isEmpty() ? pageProxyAuth.getValue() : null;
            String text = webSearchService.testPage(draftPages(), typedToken, typedProxy, url);
            long ms = (System.nanoTime() - started) / 1_000_000;
            testResult.setText(String.format(loc.getValue(NM_L.MSG_WEB_TEST_PAGE_OK), text.length(), ms,
                    StringUtils.abbreviate(StringUtils.normalizeSpace(text), 140)));
            testResult.removeClassName(CssStyles.TEXT_ERROR);
            testResult.addClassName(CssStyles.TEXT_SUCCESS);
        } catch (WebException e) {
            testResult.setText(String.format(loc.getValue(NM_L.MSG_WEB_TEST_FAILED), e.getMessage()));
            testResult.removeClassName(CssStyles.TEXT_SUCCESS);
            testResult.addClassName(CssStyles.TEXT_ERROR);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    // for tests

    List<SearchSource> getSources() {
        return sources;
    }

    IntegerField getMaxSearches() {
        return maxSearches;
    }

    TextField getProxy() {
        return proxy;
    }

    /** Stores what the page shows. */
    void saveNow() {
        save();
    }
}
