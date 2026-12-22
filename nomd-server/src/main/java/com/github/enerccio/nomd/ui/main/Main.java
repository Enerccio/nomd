package com.github.enerccio.nomd.ui.main;

import com.vaadin.flow.component.Component;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.nomd.NomdConfiguration;
import com.github.enerccio.nomd.loc.NM_L;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.github.enerccio.llm.commons.ui.dialogs.AuthorizationDialog;
import com.github.enerccio.llm.commons.ui.dialogs.DeviceApprovalDialog;
import com.github.enerccio.llm.commons.ui.main.CssRegistry;
import com.github.enerccio.llm.commons.ui.main.LoginCheckRoute;

import com.github.enerccio.llm.commons.bound.ApplicationPoint;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.OsgiService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.nomd.ui.workspace.DesktopWorkspace;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.phone.PhoneWorkspace;
import com.github.enerccio.llm.commons.ui.components.BuildInfoFooter;
import com.github.enerccio.llm.commons.ui.widgets.ThemeSwitch;
import com.github.enerccio.llm.commons.utils.BuildInfo;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.page.ExtendedClientDetails;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

@Route("/")
@Configurable(preConstruction = true)
@Extendable
public class Main extends LoginCheckRoute {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    @Autowired
    private User user;

    @Autowired
    private ApplicationPoint applicationPoint;

    @Autowired
    private OsgiService osgiService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private SessionPoint sessionPoint;

    @Autowired
    private NomdConfiguration configuration;

    private CssRegistry cssRegistry;

    public Main() {
        showLogin();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    @Override
    protected String getAppAdditionalInformation() {
        return BuildInfo.current().getNamedShortText();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    @Override
    protected String getAppTitle() {
        return "nomd";
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    @Override
    protected String getAppDescription() {
        return loc.getValue(NM_L.LABEL_APP_DESC);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    @Override
    protected String authenticatedSessionUser() {
        if (user.getId() != null) {
            return user.getLogin();
        }
        try {
            return autologinUser();
        } catch (Exception e) {
            log.warn("Cannot log in automatically (nomd-autologin)", e);
            return null;
        }
    }

    /**
     * Login of the user named by the {@code nomd-autologin} start argument when they may be logged in without a
     * password (they have none and are not locked), {@code null} otherwise (the login screen is shown).
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            locals = {@APILocals(name = "autologin", type = String.class),
                    @APILocals(name = "u", type = User.class)})
    protected String autologinUser() throws Exception {
        String autologin = configuration.getAutologin();
        if (autologin == null) {
            return null;
        }
        User u = userService.findByName(autologin);
        if (u == null || u.isDeleted() || StringUtils.isNotBlank(u.getPasswordHash())
                || u.getLockedUntil() > System.currentTimeMillis()) {
            log.warn("Cannot log in {} automatically (nomd-autologin): no such user, or it has a password or is locked",
                    autologin);
            return null;
        }
        return u.getLogin();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class),
            parameters = {@APIParameter(name = "userName", type = String.class),
                    @APIParameter(name = "password", type = String.class)})
    @Override
    protected boolean authenticate(String userName, String password) throws Exception {
        return userService.authenticate(userName, password, clientAddress());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "username", type = String.class)},
            locals = {@APILocals(name = "u", type = User.class),
                    @APILocals(name = "setting", type = UserSetting.class),
                    @APILocals(name = "details", type = ExtendedClientDetails.class),
                    @APILocals(name = "workspace", type = Workspace.class),
                    @APILocals(name = "referenceCopy", type = User.class),
                    @APILocals(name = "page", type = Component.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "e", type = Exception.class)})
    @Override
    protected void proceedWithLogin(String username) {
        try {
            User u = userService.findByName(username);

            user.setId(u.getId());
            user.setLogin(u.getLogin());
            user.setFullName(u.getFullName());

            sessionManager.userLoggedIn(user, VaadinSession.getCurrent());

            UserSetting setting = settingService.getOrCreate(UserSetting.class);
            // a user with no language of their own keeps the browser's, which the login page took
            if (setting.getLanguage() != null && !setting.getLanguage().isBlank() || sessionPoint.getLanguage() == null) {
                sessionPoint.setLanguage(loc.resolveLanguage(setting.getLanguage()));
            }
            ThemeSwitch.apply(setting.getThemeMode());

            ExtendedClientDetails details = UI.getCurrent().getPage().getExtendedClientDetails();
            boolean isPhone = details != null && details.getBodyClientWidth() < UIUtils.PHONE_MAX_WIDTH_PX;

            Workspace workspace = isPhone ? new PhoneWorkspace() : new DesktopWorkspace();
            User referenceCopy = new User();
            referenceCopy.setId(u.getId());
            referenceCopy.setLogin(u.getLogin());
            referenceCopy.setFullName(u.getFullName());
            applicationPoint.register(UI.getCurrent(), workspace, referenceCopy);
            sessionPoint.setWorkspace(workspace);
            workspace.setOnLogout(this::logout);
            Component page = workspace.create();
            add(page);
            add(new BuildInfoFooter());
            workspace.refresh();
            workspace.restoreAutosaved();
            // the browser's Back and Forward; a page opened with the address of a place shows it
            PageHistory.of(UI.getCurrent()).start(workspace, page);
            // with a saved login the page is built before the router has told its address
            UI ui = UI.getCurrent();
            ui.beforeClientResponse(ui, context -> openAsked(ui.getActiveViewLocation()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Opens what the address asks for; the history takes it out of the address, so a reload does not ask again. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "location", type = Location.class)})
    private void openAsked(Location location) {
        // a device of the OAuth device login sent the user here (/?device=<code>): ask to approve it
        DeviceApprovalDialog.openIfAsked(location, null);
        // an agent's app (an MCP client) sent the browser here (/?authorize=<request>): ask to allow it
        AuthorizationDialog.openIfAsked(location);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "attachEvent", type = AttachEvent.class)})
    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        // called also by the login, before the route is attached, so the registry is created on demand
        if (cssRegistry == null) {
            cssRegistry = new CssRegistry(this, osgiService);
        }
        cssRegistry.attach(attachEvent.getUI());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "detachEvent", type = DetachEvent.class)})
    @Override
    protected void onDetach(DetachEvent detachEvent) {
        super.onDetach(detachEvent);
        if (cssRegistry != null) {
            cssRegistry.detach();
        }
    }

}
