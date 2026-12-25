package com.github.enerccio.nomd.ui.workspace;

import com.github.enerccio.llm.commons.ui.widgets.Notification;
import java.util.LinkedHashMap;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.nomd.loc.NM_L;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.UserDialog;
import com.github.enerccio.llm.commons.ui.widgets.HTabSheet;
import com.github.enerccio.llm.commons.ui.widgets.LanguageSelector;
import com.github.enerccio.llm.commons.ui.widgets.ThemeSwitch;
import com.github.enerccio.nomd.ui.workspace.parts.*;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.ui.workspace.foods.FoodSection;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasComponents;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Configurable
@Extendable
public class DesktopWorkspace implements Workspace {

    @Autowired
    private Localization loc;

    @Autowired
    private UserService userService;

    @Autowired
    private User currentUser;

    private HTabSheet tabs;

    private final Map<Tab, WorkspaceComponent> tabToComponent = new HashMap<>();

    private final DashboardPart dashboardPart = new DashboardPart(this);
    private Component dashboardPartComponent;

    private final DiaryPart diaryPart = new DiaryPart(this);
    private Component diaryPartComponent;

    private static final String ADMIN = "admin";

    private final FoodsPart foodsPart = new FoodsPart(this);
    private final Map<FoodSection, Tab> sectionTabs = new EnumMap<>(FoodSection.class);
    private final Map<FoodSection, Div> sectionContents = new EnumMap<>(FoodSection.class);
    private final Map<FoodSection, Button> sectionOpenButtons = new EnumMap<>(FoodSection.class);
    /** The tabs by the id of their part in the address. */
    private final Map<String, Tab> tabIds = new LinkedHashMap<>();
    // the workspace selects a section's tab itself (the one the user minimized was selected): not the user picking it
    private boolean followingSections;

    private final StatisticsPart statisticsPart = new StatisticsPart(this);
    private final SupplementsPart supplementsPart = new SupplementsPart(this);
    private Component supplementsPartComponent;
    private final InventoryPart inventoryPart = new InventoryPart(this);
    private Component inventoryPartComponent;
    private final KitchenwarePart kitchenwarePart = new KitchenwarePart(this);
    private Component kitchenwarePartComponent;
    private final BloodworkPart bloodworkPart = new BloodworkPart(this);
    private Component bloodworkPartComponent;
    private final SharingPart sharingPart = new SharingPart();
    private Component sharingPartComponent;
    private Component statisticsPartComponent;

    private final UserPart userPart = new UserPart(this);
    private Component userPartComponent;

    private final AIPart aiPart = new AIPart(this);
    private Component aiPartComponent;

    private final ResourcesPart resourcesPart = new ResourcesPart(this);
    private Component resourcesPartComponent;

    private final TrashPart trashPart = new TrashPart(this);
    private Component trashPartComponent;

    private final AdminPart adminPart = new AdminPart(this);
    private Component adminPartComponent;

    private WorkspaceComponent activeComponent;
    private Button adminButton;
    private Button logoutButton;
    private LanguageSelector languageSelector;
    private boolean navigationLocked;
    private Runnable onLogout;

    public DesktopWorkspace() {

    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "vl", type = VerticalLayout.class),
                    @APILocals(name = "user", type = User.class),
                    @APILocals(name = "dashboardTab", type = Tab.class),
                    @APILocals(name = "diaryTabHeader", type = HorizontalLayout.class),
                    @APILocals(name = "diaryNameSpan", type = Span.class),
                    @APILocals(name = "diaryTab", type = Tab.class),
                    @APILocals(name = "supplementsTab", type = Tab.class),
                    @APILocals(name = "inventoryTab", type = Tab.class),
                    @APILocals(name = "kitchenwareTab", type = Tab.class),
                    @APILocals(name = "bloodworkTab", type = Tab.class),
                    @APILocals(name = "statisticsTab", type = Tab.class),
                    @APILocals(name = "sharingHeader", type = Component.class),
                    @APILocals(name = "sharingTab", type = Tab.class),
                    @APILocals(name = "userTabHeader", type = HorizontalLayout.class),
                    @APILocals(name = "userNameSpan", type = Span.class),
                    @APILocals(name = "userTab", type = Tab.class),
                    @APILocals(name = "aiTabHeader", type = HorizontalLayout.class),
                    @APILocals(name = "connNameSpan", type = Span.class),
                    @APILocals(name = "aiTab", type = Tab.class),
                    @APILocals(name = "resourcesTabHeader", type = HorizontalLayout.class),
                    @APILocals(name = "resourcesTab", type = Tab.class),
                    @APILocals(name = "trashTabHeader", type = HorizontalLayout.class),
                    @APILocals(name = "trashTab", type = Tab.class)})
    @Override
    public Component create() throws Exception {
        VerticalLayout vl = new VerticalLayout();
        vl.setSizeFull();

        tabs = new HTabSheet();
        tabs.setSizeFull();
        tabs.setTabsWidth("260px");
        tabs.setTabsMaxWidth("300px");
        vl.add(tabs);

        dashboardPartComponent = dashboardPart.create();
        diaryPartComponent = diaryPart.create();
        statisticsPartComponent = statisticsPart.create();
        supplementsPartComponent = supplementsPart.create();
        inventoryPartComponent = inventoryPart.create();
        kitchenwarePartComponent = kitchenwarePart.create();
        bloodworkPartComponent = bloodworkPart.create();
        sharingPartComponent = sharingPart.create();
        userPartComponent = userPart.create();
        aiPartComponent = aiPart.create();
        resourcesPartComponent = resourcesPart.create();
        trashPartComponent = trashPart.create();
        User user = userService.find(currentUser.getId());
        if (user != null && user.isAdmin()) {
            // its panels read what only administrators may
            adminPartComponent = adminPart.create();
        }

        Tab dashboardTab = tabs.add(tabHeader(NM_L.LABEL_DASHBOARD), dashboardPartComponent);
        tabToComponent.put(dashboardTab, dashboardPart);
        tabIds.put("dashboard", dashboardTab);

        HorizontalLayout diaryTabHeader = new HorizontalLayout();
        diaryTabHeader.setAlignItems(Alignment.CENTER);
        diaryTabHeader.setSpacing(true);
        Span diaryNameSpan = new Span(loc.getValue(NM_L.LABEL_DIARY));
        diaryTabHeader.add(diaryNameSpan);

        Tab diaryTab = tabs.add(diaryTabHeader, diaryPartComponent);
        tabToComponent.put(diaryTab, diaryPart);
        tabIds.put("diary", diaryTab);

        addFoodSections();

        Tab supplementsTab = tabs.add(tabHeader(NM_L.LABEL_SUPPLEMENTS), supplementsPartComponent);
        tabToComponent.put(supplementsTab, supplementsPart);
        tabIds.put("supplements", supplementsTab);

        Tab inventoryTab = tabs.add(tabHeader(NM_L.LABEL_INVENTORY), inventoryPartComponent);
        tabToComponent.put(inventoryTab, inventoryPart);
        tabIds.put("inventory", inventoryTab);

        Tab kitchenwareTab = tabs.add(tabHeader(NM_L.LABEL_KITCHENWARE), kitchenwarePartComponent);
        tabToComponent.put(kitchenwareTab, kitchenwarePart);
        tabIds.put("kitchenware", kitchenwareTab);

        Tab bloodworkTab = tabs.add(tabHeader(NM_L.LABEL_BLOODWORK), bloodworkPartComponent);
        tabToComponent.put(bloodworkTab, bloodworkPart);
        tabIds.put("bloodwork", bloodworkTab);

        Tab statisticsTab = tabs.add(tabHeader(NM_L.LABEL_STATISTICS), statisticsPartComponent);
        tabToComponent.put(statisticsTab, statisticsPart);
        tabIds.put("statistics", statisticsTab);

        // how many offers wait, beside the name
        Component sharingHeader = tabHeader(NM_L.LABEL_SHARING);
        ((HasComponents) sharingHeader).add(sharingPart.getBadge());
        Tab sharingTab = tabs.add(sharingHeader, sharingPartComponent);
        tabToComponent.put(sharingTab, sharingPart);
        tabIds.put("sharing", sharingTab);

        HorizontalLayout userTabHeader = new HorizontalLayout();
        userTabHeader.setAlignItems(Alignment.CENTER);
        userTabHeader.setSpacing(true);
        Span userNameSpan = new Span(loc.getValue(NM_L.LABEL_SETTINGS));
        userTabHeader.add(userNameSpan);

        Tab userTab = tabs.add(userTabHeader, userPartComponent);
        tabToComponent.put(userTab, userPart);
        tabIds.put("settings", userTab);

        HorizontalLayout aiTabHeader = new HorizontalLayout();
        aiTabHeader.setAlignItems(Alignment.CENTER);
        aiTabHeader.setSpacing(true);
        Span connNameSpan = new Span(loc.getValue(NM_L.LABEL_MODELS));
        aiTabHeader.add(connNameSpan);

        Tab aiTab = tabs.add(aiTabHeader, aiPartComponent);
        tabToComponent.put(aiTab, aiPart);
        tabIds.put("models", aiTab);

        HorizontalLayout resourcesTabHeader = new HorizontalLayout();
        resourcesTabHeader.setAlignItems(Alignment.CENTER);
        resourcesTabHeader.setSpacing(true);
        resourcesTabHeader.add(new Span(loc.getValue(NM_L.LABEL_RESOURCES)));

        Tab resourcesTab = tabs.add(resourcesTabHeader, resourcesPartComponent);
        tabToComponent.put(resourcesTab, resourcesPart);
        tabIds.put("resources", resourcesTab);

        HorizontalLayout trashTabHeader = new HorizontalLayout();
        trashTabHeader.setAlignItems(Alignment.CENTER);
        trashTabHeader.setSpacing(true);
        trashTabHeader.add(new Span(loc.getValue(L.LABEL_TRASH)));

        Tab trashTab = tabs.add(trashTabHeader, trashPartComponent);
        tabToComponent.put(trashTab, trashPart);
        tabIds.put("trash", trashTab);

        tabs.setFooterComponent(createFooter(user));

        tabs.addSelectedChangeListener(e -> {
            PageHistory.changed(PageHistory.Change.OPEN);
            FoodSection section = sectionOf(e.getSelectedTab());
            if (section != null) {
                sectionContents.get(section).add(foodsPart.getComponent());
                if (!followingSections) {
                    foodsPart.showOnly(section);
                }
            }
            updateSectionButtons();
            WorkspaceComponent selected = tabToComponent.get(e.getSelectedTab());
            if (selected != null && selected == activeComponent) {
                // another section of the same part
                return;
            }
            if (activeComponent != null) {
                try {
                    activeComponent.onTabClosed();
                } catch (Exception ex) {
                    UIUtils.internalServerError(loc, ex);
                }
            }

            WorkspaceComponent workspaceComponent = tabToComponent.get(e.getSelectedTab());
            activeComponent = workspaceComponent;
            if (workspaceComponent != null) {
                try {
                    workspaceComponent.onTabSwitched();
                } catch (Exception ex) {
                    UIUtils.internalServerError(loc, ex);
                }
            }
        });

        activeComponent = dashboardPart;

        return vl;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "label", type = NM_L.class)},
            locals = {@APILocals(name = "header", type = HorizontalLayout.class)})
    private Component tabHeader(NM_L label) {
        HorizontalLayout header = new HorizontalLayout();
        header.setAlignItems(Alignment.CENTER);
        header.setSpacing(true);
        header.add(new Span(loc.getValue(label)));
        return header;
    }

    /**
     * Recipes, custom foods and the food database: three tabs of the navigation over one dock (FoodsPart), which moves
     * under the tab picked. A tab whose section is not on screen has a button that opens it beside the others.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "dock", type = Component.class),
                    @APILocals(name = "section", type = FoodSection.class),
                    @APILocals(name = "header", type = HorizontalLayout.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "open", type = Button.class),
                    @APILocals(name = "content", type = Div.class),
                    @APILocals(name = "tab", type = Tab.class)})
    private void addFoodSections() throws Exception {
        Component dock = foodsPart.create();
        for (FoodSection section : FoodSection.values()) {
            HorizontalLayout header = new HorizontalLayout();
            header.setAlignItems(Alignment.CENTER);
            header.setSpacing(true);
            header.addClassName(NomdCssStyles.FOOD_SECTION_TAB);
            Span name = new Span(loc.getValue(section.getLabel()));
            Button open = new Button(Solid.PLUS.create());
            open.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_SMALL);
            open.addClassName(NomdCssStyles.FOOD_SECTION_OPEN);
            open.setTooltipText(loc.getValue(NM_L.LABEL_OPEN_BESIDE));
            open.setAriaLabel(loc.getValue(NM_L.LABEL_OPEN_BESIDE));
            open.setVisible(false);
            // the click opens the section beside the others, it does not pick its tab
            JavascriptLibrary.keepClickInside(open.getElement());
            open.addClickListener(event -> foodsPart.openBeside(section));
            header.add(name, open);
            Div content = new Div();
            content.setSizeFull();
            content.addClassName(NomdCssStyles.FOOD_SECTION_CONTENT);
            Tab tab = tabs.add(header, content);
            tabToComponent.put(tab, foodsPart);
            tabIds.put(section.getId(), tab);
            sectionTabs.put(section, tab);
            sectionContents.put(section, content);
            sectionOpenButtons.put(section, open);
        }
        sectionContents.get(FoodSection.values()[0]).add(dock);
        foodsPart.setOnChange(this::followSections);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    @Override
    public boolean opensFoods() {
        return true;
    }

    /** Picks the food's section (alone on screen) and shows the food there. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "section", type = FoodSection.class)})
    @Override
    public void openFood(Food food) {
        FoodSection section = FoodSection.of(food);
        if (sectionOf(tabs.getSelectedTab()) == section) {
            foodsPart.showOnly(section);
        } else {
            tabs.setSelectedTab(sectionTabs.get(section));
        }
        foodsPart.open(food);
    }

    /** The sections on screen changed: the tab of one of them stays picked, the buttons show what can open beside. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "selected", type = FoodSection.class),
                    @APILocals(name = "shown", type = List.class)})
    private void followSections() {
        PageHistory.changed(PageHistory.Change.OPEN);
        FoodSection selected = sectionOf(tabs.getSelectedTab());
        List<FoodSection> shown = foodsPart.getShown();
        if (selected != null && !shown.contains(selected) && !shown.isEmpty()) {
            followingSections = true;
            try {
                // the dock moves first: the tab sheet disables what stays under the tab it leaves
                sectionContents.get(shown.get(0)).add(foodsPart.getComponent());
                tabs.setSelectedTab(sectionTabs.get(shown.get(0)));
            } finally {
                followingSections = false;
            }
        }
        updateSectionButtons();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "section", type = FoodSection.class)})
    private void updateSectionButtons() {
        boolean inFoods = sectionOf(tabs.getSelectedTab()) != null;
        for (FoodSection section : sectionOpenButtons.keySet()) {
            sectionOpenButtons.get(section).setVisible(inFoods && !foodsPart.isShown(section));
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = FoodSection.class),
            parameters = {@APIParameter(name = "tab", type = Tab.class)},
            locals = {@APILocals(name = "section", type = FoodSection.class)})
    private FoodSection sectionOf(Tab tab) {
        for (FoodSection section : sectionTabs.keySet()) {
            if (sectionTabs.get(section).equals(tab)) {
                return section;
            }
        }
        return null;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "user", type = User.class)},
            locals = {@APILocals(name = "footer", type = VerticalLayout.class),
                    @APILocals(name = "languageRow", type = HorizontalLayout.class),
                    @APILocals(name = "changePasswordButton", type = Button.class)})
    private Component createFooter(User user) {
        VerticalLayout footer = new VerticalLayout();
        footer.setPadding(false);
        footer.setSpacing(true);
        footer.setWidthFull();

        if (user != null && user.isAdmin()) {
            footer.add(createAdminFooter());
        }

        languageSelector = new LanguageSelector();
        languageSelector.setWidthFull();
        // the language and, beside it, the switch of the light and dark theme (kept in the user's settings)
        HorizontalLayout languageRow = new HorizontalLayout(languageSelector, new ThemeSwitch());
        languageRow.setWidthFull();
        languageRow.setPadding(false);
        languageRow.setAlignItems(Alignment.END);
        languageRow.setFlexGrow(1, languageSelector);
        footer.add(languageRow);

        Button changePasswordButton = new Button(loc.getValue(L.LABEL_CHANGE_PASSWORD), Solid.KEY.create());
        changePasswordButton.setWidthFull();
        changePasswordButton.addClickListener(e -> {
            try {
                UserDialog dialog = new UserDialog(userService.find(currentUser.getId()), true);
                dialog.setSelfEdit(true);
                dialog.create();
                dialog.open();
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        footer.add(changePasswordButton);

        if (onLogout != null) {
            logoutButton = new Button(loc.getValue(NM_L.LABEL_LOGOUT), Solid.SIGN_OUT_ALT.create());
            logoutButton.setWidthFull();
            logoutButton.addClickListener(e -> onLogout.run());
            footer.add(logoutButton);
        }

        return footer;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class))
    private Component createAdminFooter() {
        adminButton = new Button(loc.getValue(NM_L.LABEL_ADMIN), Solid.USER_TIE.create());
        adminButton.setWidthFull();
        adminButton.addClickListener(e -> showAdmin());
        return adminButton;
    }

    /** The administration, in place of a tab. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "ex", type = Exception.class)})
    private void showAdmin() {
        if (activeComponent == adminPart) {
            return;
        }
        if (activeComponent != null) {
            try {
                activeComponent.onTabClosed();
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        }
        tabs.setCustomContent(adminPartComponent);
        activeComponent = adminPart;
        try {
            adminPart.onTabSwitched();
        } catch (Exception ex) {
            UIUtils.internalServerError(loc, ex);
        }
        PageHistory.changed(PageHistory.Change.OPEN);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Map.class),
            locals = {@APILocals(name = "section", type = FoodSection.class),
                    @APILocals(name = "id", type = String.class)})
    @Override
    public Map<String, String> location() {
        if (activeComponent == adminPart) {
            return Workspace.address(ADMIN, false, adminPart.location());
        }
        FoodSection section = sectionOf(tabs.getSelectedTab());
        if (section != null) {
            return Workspace.address(section.getId(), false, foodsPart.location(section));
        }
        for (String id : tabIds.keySet()) {
            if (tabIds.get(id).equals(tabs.getSelectedTab())) {
                return Workspace.address(id, activeComponent == dashboardPart, activeComponent.location());
            }
        }
        return Map.of();
    }

    /** Unsaved settings keep the page on them; an unsaved food that would go is asked about first. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "target", type = Map.class),
                          @APIParameter(name = "then", type = Runnable.class)},
            locals = {@APILocals(name = "id", type = String.class),
                      @APILocals(name = "section", type = FoodSection.class)})
    @Override
    public void leave(Map<String, String> target, Runnable then) {
        String id = target.get(VIEW);
        if (navigationLocked && !location().getOrDefault(VIEW, "").equals(id)) {
            Notification.warning(loc.getValue(NM_L.MSG_UNSAVED_SETTINGS));
            return;
        }
        FoodSection section = sectionOf(tabIds.get(id));
        if (section == null) {
            then.run();
        } else {
            foodsPart.leave(section, target, then);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "location", type = Map.class)},
            locals = {@APILocals(name = "id", type = String.class),
                      @APILocals(name = "tab", type = Tab.class),
                      @APILocals(name = "section", type = FoodSection.class)})
    @Override
    public void show(Map<String, String> location) {
        String id = location.get(VIEW);
        // only who has the button may see the administration
        if (ADMIN.equals(id) && adminButton != null) {
            showAdmin();
            adminPart.show(location);
            return;
        }
        Tab tab = tabIds.get(id);
        if (tab == null) {
            tab = tabIds.values().iterator().next();
        }
        tabs.setSelectedTab(tab);
        FoodSection section = sectionOf(tab);
        if (section != null) {
            foodsPart.show(section, location);
        } else {
            tabToComponent.get(tab).show(location);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "locked", type = boolean.class)},
            locals = {@APILocals(name = "selectedTab", type = Tab.class),
                    @APILocals(name = "tab", type = Tab.class)})
    @Override
    public void setNavigationLocked(boolean locked) {
        navigationLocked = locked;
        Tab selectedTab = tabs.getSelectedTab();
        for (Tab tab : tabToComponent.keySet()) {
            tab.setEnabled(!locked || tab.equals(selectedTab));
        }
        if (adminButton != null) {
            adminButton.setEnabled(!locked);
        }
        if (languageSelector != null) {
            languageSelector.setEnabled(!locked);
        }
        if (logoutButton != null) {
            logoutButton.setEnabled(!locked);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    @Override
    public boolean isNavigationLocked() {
        return navigationLocked;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Runnable.class))
    @Override
    public Runnable getOnLogout() {
        return onLogout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onLogout", type = Runnable.class)})
    @Override
    public void setOnLogout(Runnable onLogout) {
        this.onLogout = onLogout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void refresh() throws Exception {
        dashboardPart.refresh();
        diaryPart.refresh();
        statisticsPart.refresh();
        supplementsPart.refresh();
        inventoryPart.refresh();
        kitchenwarePart.refresh();
        bloodworkPart.refresh();
        sharingPart.refresh();
        userPart.refresh();
        aiPart.refresh();
        resourcesPart.refresh();
        trashPart.refresh();
        if (adminPartComponent != null) {
            adminPart.refresh();
        }
    }

}