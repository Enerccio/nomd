package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.nomd.domain.web.PageConfig;
import com.github.enerccio.nomd.domain.web.SearchResult;
import com.github.enerccio.nomd.domain.web.SearchSource;
import com.github.enerccio.nomd.domain.web.WebException;
import com.github.enerccio.nomd.domain.web.WebSearchConfig;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The web search of the language models: the sources and the page reader the administrators set up (one for the
 * installation, in {@code NomdAppSettings}, its secrets encrypted), who may use it (administrators, and the users given
 * {@code PermissionType.WEB_SEARCH}), the model that does it for a user, and one search or one page.
 */
public interface WebSearchService {

    /** The secret of the proxy's login, {@code user:password}. */
    String PROXY_SECRET = WebSearchConfig.PROXY_SECRET;
    /** The secret of the page reader's (crawl4ai's) bearer token. */
    String TOKEN_SECRET = PageConfig.TOKEN_SECRET;
    /** The secret of the login of the proxy of direct page reads. */
    String PAGE_PROXY_SECRET = "pageProxy";

    /** The options as set up, with the names of the secrets that are kept (never their values). */
    record Options(WebSearchConfig search, PageConfig pages, Set<String> secrets) {
    }

    /** The options for the administrators' page. Administrators only. */
    Options options() throws Exception;

    /**
     * Keeps the options. {@code secrets} are changes: a name with no entry stays, a blank value removes it, any other
     * sets it; the keys of sources no longer in the options are removed. Administrators only.
     */
    void save(WebSearchConfig search, PageConfig pages, Map<String, String> secrets) throws Exception;

    /** Whether the current user's models may use the web: an administrator, or the permission is granted. */
    boolean allowed() throws Exception;

    /** Whether a search source may be used (a page can always be read). */
    boolean searchable() throws Exception;

    /** The model that looks things up for the user: their choice, else {@code conversation}. */
    AI model(AI conversation) throws Exception;

    /** The user's choice of the model, {@code null} for the model of the conversation. */
    AI chosenModel() throws Exception;

    /** Sets the user's choice; {@code null}: the model of the conversation. */
    void setModel(AI ai) throws Exception;

    /** The models the user may choose. */
    List<AI> models() throws Exception;

    /** The options of searching as set up, without secrets (the limits, the sources). */
    WebSearchConfig searchConfig() throws Exception;

    /** The names of the usable sources, in the order they are tried. */
    List<String> sourceNames() throws Exception;

    /** One search with the saved options: the named source, else the first that gives anything. The text for a model. */
    String search(String query, String source) throws Exception, WebException;

    /**
     * One page or document (a PDF) with the saved options: its text for a model, one part of a long one or, with
     * {@code find}, the passages with those words.
     */
    String page(String url, String find, Integer part) throws Exception, WebException;

    /**
     * One search with a source as it is being set up, for the administrators' test. A blank key or proxy login is the
     * saved one.
     */
    SearchResult testSearch(WebSearchConfig search, SearchSource source, String typedKey, String typedProxyAuth,
                            String query) throws Exception, WebException;

    /** One page with the page options as they are being set up; the text. A blank token or proxy login is the saved one. */
    String testPage(PageConfig pages, String typedToken, String typedProxyAuth, String url) throws Exception, WebException;
}
