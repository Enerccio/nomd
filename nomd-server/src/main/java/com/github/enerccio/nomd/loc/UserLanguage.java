package com.github.enerccio.nomd.loc;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.Localization;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * The language of the current user for the names of foods and activities translated by an administrator: the user's
 * language setting, else the language of the session (the server's default). Read once a request, so it also works for
 * the HTTP API, which has no session of the UI.
 */
public class UserLanguage {

    private static final String ATTRIBUTE = UserLanguage.class.getName();

    @Autowired
    private SettingService settingService;

    @Autowired
    private Localization loc;

    /** The language's code ({@code cs}). */
    public String code() {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null && request.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof String code) {
            return code;
        }
        String code = null;
        try {
            code = settingService.getUserSetting().getLanguage();
        } catch (Exception e) {
            // no user (a background job): the session's language
        }
        if (code == null || code.isBlank()) {
            code = loc.getCurrentLanguage().code();
        }
        if (request != null) {
            request.setAttribute(ATTRIBUTE, code, RequestAttributes.SCOPE_REQUEST);
        }
        return code;
    }
}
