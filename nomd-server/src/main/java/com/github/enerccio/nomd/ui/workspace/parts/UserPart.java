package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.nomd.ui.workspace.PartTabs;
import java.util.Map;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.nomd.loc.NM_L;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.ui.components.WebhooksView;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.parts.settings.DiarySettingsSection;
import com.github.enerccio.nomd.ui.workspace.parts.settings.LabelTemplatesSection;
import com.github.enerccio.nomd.ui.workspace.parts.settings.TargetsSection;
import com.github.enerccio.nomd.ui.workspace.parts.settings.UserProfileSection;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.ui.widgets.UserExtensionAccordion;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.accordion.Accordion;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.component.tabs.TabSheet;
import com.github.enerccio.llm.commons.ui.components.ApiKeysView;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * The settings of the user: the general ones and a panel for every extension that has settings (extensions fill the
 * accordion by decorating {@link #refresh()} and {@link #save()}).
 */
@Configurable
@Extendable
public class UserPart implements WorkspaceComponent {

    private static final String CHANGE_TRACKED_KEY = UserPart.class.getName() + ".changeTracked";

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Autowired
    private AIService aiService;

    @Autowired
    private EnergyProfileService energyProfileService;

    private final Workspace workspace;

    private VerticalLayout mainLayout;
    private TabSheet tabSheet;
    private PartTabs partTabs;
    protected Span unsavedChangesSpan;
    protected Button discardButton;

    private ComboBox<AI> defaultModelCombo;
    /** The model that looks things up on the web; shown only to a user who may use the web. */
    private ComboBox<AI> webSearchModelCombo;

    @Autowired
    private com.github.enerccio.nomd.domain.service.WebSearchService webSearchService;
    private Select<Boolean> portionsFirstSelect;
    private TimePicker dayStartPicker;
    private DatePicker trackingStartPicker;

    // age, sex, height, weight and the daily energy
    private final UserProfileSection profileSection = new UserProfileSection();

    // the nutrition labels foods are shown and entered by
    private final LabelTemplatesSection labelsSection = new LabelTemplatesSection();

    // the diary's groups and warnings
    private final DiarySettingsSection diarySection = new DiarySettingsSection();

    // the nutrients' minimums, maximums and upper limits
    private final TargetsSection targetsSection = new TargetsSection();

    // extensions add their settings here
    private Accordion extensionSettings;

    private UserSetting userSetting;

    // true while refresh() (and the extension decorators around it) fills the fields
    private boolean loading;
    private boolean changed;

    public UserPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String getName() {
        return loc.getValue(NM_L.LABEL_SETTINGS);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "headerLayout", type = Component.class),
                    @APILocals(name = "defaultsFormLayout", type = FormLayout.class),
                    @APILocals(name = "generalLayout", type = Div.class),
                    @APILocals(name = "labelsLayout", type = Component.class),
                    @APILocals(name = "diaryLayout", type = Component.class),
                    @APILocals(name = "targetsLayout", type = Component.class)})
    @Override
    public Component create() throws Exception {
        mainLayout = new VerticalLayout();
        mainLayout.setSizeFull();
        mainLayout.setPadding(true);
        mainLayout.setSpacing(true);

        Component headerLayout = createHeader();

        createFields();

        tabSheet = new TabSheet();
        tabSheet.setSizeFull();
        tabSheet.addClassName(CssStyles.MIN_HEIGHT_0);

        FormLayout defaultsFormLayout = new FormLayout();
        defaultsFormLayout.setWidthFull();
        defaultsFormLayout.add(defaultModelCombo, webSearchModelCombo, portionsFirstSelect, dayStartPicker, trackingStartPicker);

        Div generalLayout = new Div(defaultsFormLayout, profileSection.create());
        generalLayout.addClassName(NomdCssStyles.SETTINGS_GENERAL);
        tabSheet.add(loc.getValue(L.LABEL_GENERAL_SETTINGS), generalLayout);

        Component labelsLayout = labelsSection.create();
        labelsSection.setOnChange(() -> {
            if (!loading) {
                setChanged(true);
            }
        });
        tabSheet.add(loc.getValue(NM_L.LABEL_NUTRITION_LABELS), labelsLayout);

        Component diaryLayout = diarySection.create();
        diarySection.setOnChange(() -> {
            if (!loading) {
                setChanged(true);
            }
        });
        tabSheet.add(loc.getValue(NM_L.LABEL_DIARY), diaryLayout);

        Component targetsLayout = targetsSection.create();
        targetsSection.setOnChange(() -> {
            if (!loading) {
                setChanged(true);
            }
        });
        tabSheet.add(loc.getValue(NM_L.LABEL_TARGETS), targetsLayout);

        // the panels the extensions add (the prompt history, ...)
        extensionSettings = new UserExtensionAccordion();
        extensionSettings.setSizeFull();
        tabSheet.add(loc.getValue(NM_L.LABEL_EXTENSION_SETTINGS), extensionSettings);

        tabSheet.add(loc.getValue(L.LABEL_API_KEYS), new ApiKeysView());
        tabSheet.add(loc.getValue(L.LABEL_WEBHOOKS), new WebhooksView());

        partTabs = new PartTabs(List.of("general", "labels", "diary", "targets", "extensions", "api-keys", "webhooks"),
                tabSheet::getSelectedIndex, tabSheet::setSelectedIndex);
        tabSheet.addSelectedChangeListener(e -> PageHistory.changed(PageHistory.Change.OPEN));

        mainLayout.add(headerLayout, tabSheet);
        mainLayout.setFlexGrow(1, tabSheet);

        refresh();

        return mainLayout;
    }

    /**
     * The top of the part: the title, the unsaved changes hint and the buttons. {@link #unsavedChangesSpan} and
     * {@link #discardButton} must be created here, the change tracking toggles them.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "headerLayout", type = HorizontalLayout.class),
                    @APILocals(name = "titleSpan", type = Span.class),
                    @APILocals(name = "saveButton", type = Button.class)})
    protected Component createHeader() {
        HorizontalLayout headerLayout = new HorizontalLayout();
        headerLayout.setWidthFull();
        headerLayout.setAlignItems(FlexComponent.Alignment.CENTER);

        Span titleSpan = createTitle();
        unsavedChangesSpan = createUnsavedChangesSpan();

        discardButton = createDiscardButton();
        Button saveButton = createSaveButton();

        headerLayout.add(titleSpan, unsavedChangesSpan, discardButton, saveButton);
        headerLayout.setFlexGrow(1, titleSpan);
        headerLayout.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        return headerLayout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Span.class),
            locals = {@APILocals(name = "titleSpan", type = Span.class)})
    protected Span createTitle() {
        Span titleSpan = new Span(loc.getValue(NM_L.LABEL_SETTINGS));
        titleSpan.addClassName(CssStyles.SECTION_TITLE);
        return titleSpan;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Span.class),
            locals = {@APILocals(name = "span", type = Span.class)})
    protected Span createUnsavedChangesSpan() {
        Span span = new Span(loc.getValue(NM_L.MSG_UNSAVED_SETTINGS));
        span.addClassName(CssStyles.TEXT_ERROR);
        span.setVisible(false);
        return span;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            locals = {@APILocals(name = "button", type = Button.class)})
    protected Button createDiscardButton() {
        Button button = new Button(loc.getValue(NM_L.LABEL_DISCARD_CHANGES), event -> discard());
        button.setEnabled(false);
        return button;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            locals = {@APILocals(name = "button", type = Button.class)})
    protected Button createSaveButton() {
        Button button = new Button(loc.getValue(L.LABEL_SAVE), event -> save());
        button.setThemeName("primary");
        return button;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void createFields() {
        defaultModelCombo = new ComboBox<>(loc.getValue(NM_L.LABEL_DEFAULT_MODEL));
        defaultModelCombo.setWidthFull();
        defaultModelCombo.setItemLabelGenerator(AI::getName);
        defaultModelCombo.setClearButtonVisible(true);
        webSearchModelCombo = new ComboBox<>(loc.getValue(NM_L.LABEL_WEB_SEARCH_MODEL));
        webSearchModelCombo.setWidthFull();
        webSearchModelCombo.setItemLabelGenerator(AI::getName);
        webSearchModelCombo.setClearButtonVisible(true);
        webSearchModelCombo.setHelperText(loc.getValue(NM_L.MSG_WEB_SEARCH_MODEL_HINT));
        portionsFirstSelect = new Select<>();
        portionsFirstSelect.setLabel(loc.getValue(NM_L.LABEL_DEFAULT_UNIT));
        portionsFirstSelect.setItems(false, true);
        portionsFirstSelect.setItemLabelGenerator(first -> loc.getValue(first ? NM_L.LABEL_FIRST_PORTION
                : NM_L.LABEL_GRAMS));
        portionsFirstSelect.setHelperText(loc.getValue(NM_L.MSG_DEFAULT_UNIT_HINT));
        dayStartPicker = new TimePicker(loc.getValue(NM_L.LABEL_DAY_STARTS));
        dayStartPicker.setStep(Duration.ofMinutes(15));
        dayStartPicker.setHelperText(loc.getValue(NM_L.MSG_DAY_START_HINT));
        trackingStartPicker = new DatePicker(loc.getValue(NM_L.LABEL_TRACKING_START));
        trackingStartPicker.setLocale(loc.getLocale());
        trackingStartPicker.setClearButtonVisible(true);
        trackingStartPicker.setHelperText(loc.getValue(NM_L.MSG_TRACKING_START_HINT));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "allModels", type = List.class),
                    @APILocals(name = "defaultModelId", type = Long.class),
                    @APILocals(name = "selectedModel", type = AI.class),
                    @APILocals(name = "e", type = Exception.class)})
    @Override
    public void refresh() throws Exception {
        loading = true;
        try {
            userSetting = settingService.getOrCreate(UserSetting.class);

            List<AI> allModels = aiService.findAllForUser();
            defaultModelCombo.setItems(allModels);

            Long defaultModelId = userSetting.getDefaultModel();
            if (defaultModelId != null) {
                AI selectedModel = aiService.find(defaultModelId);
                if (selectedModel != null && !selectedModel.isDeleted()) {
                    defaultModelCombo.setValue(selectedModel);
                } else {
                    defaultModelCombo.setValue(null);
                }
            } else {
                defaultModelCombo.setValue(null);
            }
            webSearchModelCombo.setItems(allModels);
            webSearchModelCombo.setValue(allModels.stream()
                    .filter(ai -> !ai.isDeleted() && ai.getId().equals(userSetting.getWebSearchAiId()))
                    .findFirst().orElse(null));
            webSearchModelCombo.setVisible(webSearchService.allowed());
            portionsFirstSelect.setValue(userSetting.isPortionsFirst());
            dayStartPicker.setValue(userSetting.getDayStart());
            trackingStartPicker.setMax(userSetting.dayOf(LocalDateTime.now()));
            trackingStartPicker.setValue(userSetting.getTrackingStart());
            profileSection.load(userSetting);
            labelsSection.load(userSetting);
            diarySection.load(userSetting);
            targetsSection.load();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        } finally {
            finishLoading();
        }
    }

    /**
     * Extension decorators fill their settings forms after refresh() returns, so the fields are tracked (and the
     * loaded values accepted as unchanged) only before the response is sent.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void finishLoading() {
        mainLayout.getElement().getNode().runWhenAttached(ui -> ui.beforeClientResponse(mainLayout, ctx -> {
            trackChanges(mainLayout);
            // a TabSheet keeps only the content of the selected tab in the component tree
            for (int i = 0; i < tabSheet.getTabCount(); i++) {
                trackChanges(tabSheet.getComponent(tabSheet.getTabAt(i)));
            }
            loading = false;
            setChanged(false);
        }));
    }

    /**
     * Listens to every field of the part, including the extension settings forms. Any change outside of refresh()
     * locks the workspace navigation until the settings are saved or discarded.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "component", type = Component.class)},
            locals = {@APILocals(name = "field", type = HasValue.class)})
    private void trackChanges(Component component) {
        if (component instanceof HasValue<?, ?> field && ComponentUtil.getData(component, CHANGE_TRACKED_KEY) == null) {
            ComponentUtil.setData(component, CHANGE_TRACKED_KEY, Boolean.TRUE);
            field.addValueChangeListener(e -> {
                if (!loading) {
                    setChanged(true);
                }
            });
        }
        component.getChildren().forEach(this::trackChanges);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "changed", type = boolean.class)})
    private void setChanged(boolean changed) {
        if (this.changed == changed) {
            return;
        }
        this.changed = changed;
        unsavedChangesSpan.setVisible(changed);
        discardButton.setEnabled(changed);
        workspace.setNavigationLocked(changed);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void discard() {
        try {
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "stored", type = UserSetting.class),
                    @APILocals(name = "selectedModel", type = AI.class),
                    @APILocals(name = "trackingStart", type = LocalDate.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        if (userSetting == null) {
            return;
        }

        try {
            UserSetting stored = settingService.getOrCreate(UserSetting.class);
            if (!Objects.equals(time(stored), time(userSetting))) {
                // saved elsewhere since this page read them (another window, the phone, a food's page): saving the
                // page's copy would put back what it holds of every other setting
                Notification.error(loc.getValue(NM_L.ERROR_SETTINGS_CHANGED_ELSEWHERE));
                refresh();
                return;
            }
            if (!diarySection.validatePrompts()) {
                Notification.error(loc.getValue(NM_L.ERROR_PROMPTS_INVALID));
                return;
            }
            if (!diarySection.validateMacros()) {
                Notification.error(loc.getValue(NM_L.ERROR_SHARES_NOT_100));
                return;
            }
            AI selectedModel = defaultModelCombo.getValue();
            userSetting.setDefaultModel(selectedModel != null ? selectedModel.getId() : null);
            userSetting.setWebSearchAiId(webSearchModelCombo.getValue() == null ? null
                    : webSearchModelCombo.getValue().getId());

            userSetting.setPortionsFirst(Boolean.TRUE.equals(portionsFirstSelect.getValue()));
            userSetting.setDayStart(dayStartPicker.getValue() == null ? UserSetting.DEFAULT_DAY_START
                    : dayStartPicker.getValue().withSecond(0).withNano(0));
            LocalDate trackingStart = trackingStartPicker.getValue();
            userSetting.setTrackingStart(trackingStart == null || trackingStart.isAfter(userSetting.dayOf(LocalDateTime.now()))
                    ? null : trackingStart);
            labelsSection.apply(userSetting);
            diarySection.apply(userSetting);
            targetsSection.apply();
            profileSection.apply();
            energyProfileService.save(userSetting, profileSection.getManualLimit());
            setChanged(false);
            Notification.success(loc.getValue(L.MSG_SETTINGS_SAVED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** When the settings were saved last (a Timestamp read from the database is not equal to a Date of the same time). */
    private static Long time(UserSetting setting) {
        return setting.getModification() == null ? null : setting.getModification().getTime();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabSwitched() throws Exception {
        refresh();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabClosed() throws Exception {

    }

    /** The tab shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Map.class))
    @Override
    public Map<String, String> location() {
        return partTabs.location();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "location", type = Map.class)})
    @Override
    public void show(Map<String, String> location) {
        partTabs.show(location);
    }

}
