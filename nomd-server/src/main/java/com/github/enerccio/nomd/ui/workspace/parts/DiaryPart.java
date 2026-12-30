package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import java.time.format.DateTimeParseException;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.llm.commons.domain.security.model.User;
import java.util.concurrent.CancellationException;
import java.util.Locale;
import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.springframework.web.context.request.RequestAttributes;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.UI;
import com.github.enerccio.nomd.ui.workspace.diary.CheatRepayDialog;
import com.github.enerccio.nomd.ui.workspace.diary.SaveCaloriesDialog;
import com.github.enerccio.nomd.ui.workspace.diary.DiarySearchDialog;
import com.github.enerccio.nomd.ui.workspace.diary.DayCountryDialog;
import com.github.enerccio.nomd.domain.Countries;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.label.LabelItems;
import com.github.enerccio.nomd.domain.label.LabelTemplate;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import com.github.enerccio.nomd.ui.workspace.foods.MicroEstimateDialog;
import com.github.enerccio.nomd.ui.workspace.foods.NutrientEstimateDialog;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.DataChangesOnPage;
import com.github.enerccio.nomd.ui.DayTurn;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientDetails;
import com.github.enerccio.nomd.ui.components.food.NutritionLabel;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryCalendar;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryDayMemory;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryChat;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryInfoPanel;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryTable;
import com.github.enerccio.nomd.ui.workspace.diary.LlmExportDialog;
import com.github.enerccio.nomd.ui.workspace.diary.NutrientSourcesDialog;
import com.github.enerccio.nomd.ui.workspace.diary.OpinionDialog;
import com.github.enerccio.nomd.ui.workspace.diary.WaterDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.EatDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.PlannedRecipes;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.shared.Registration;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The food diary of a day: the day's table (Biometrics, the user's groups, Other) with the calendar beside it, the
 * information on the day under it (energy, macronutrient bars, summary, the language model's note, the energy by group
 * and by food category), then the calories and macronutrients and the other nutrients of what is selected (the whole
 * day when nothing is). A day can be finished: it is read only then, until it is opened again. At the end the export
 * and import of the user's data file.
 */
@Configurable
@Extendable
public class DiaryPart implements WorkspaceComponent {

    private static final Logger log = LoggerFactory.getLogger(DiaryPart.class);

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    @Autowired
    private DataTransferService dataTransferService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private WaterEstimateService waterEstimateService;

    @Autowired
    private NutrientEstimateService nutrientEstimateService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private SupplementStackService stackService;

    @Autowired
    private TrackingStartService trackingStart;

    private UnorderedList importWarnings;

    private final Workspace workspace;
    private final DiaryTable table = new DiaryTable();
    private final DiaryCalendar calendar = new DiaryCalendar();
    /** The recipes to be cooked on the day; they count nothing. */
    private PlannedRecipes toCook;
    private final DiaryInfoPanel info = new DiaryInfoPanel();
    private final DiaryChat chat = new DiaryChat();
    private final NutritionLabel label = new NutritionLabel();
    private final Map<Nutrient, Double> selectedValues = new EnumMap<>(Nutrient.class);
    private final NutrientDetails details = new NutrientDetails(false, selectedValues);
    private final Span dayTitle = new Span();
    private final Span finishedBadge = new Span();
    private final Span selectionTitle = new Span();
    // how much of the shown values the language model estimated
    private final Span estimatedShare = new Span();
    private Button finishButton;
    /** The country of the day: a globe, with the country's name when the day has its own. */
    private Button countryButton;
    /** The day's own country, {@code null} for where the user lives. */
    private String dayCountry;
    /** Marks the day as a cheat meal, or takes it back. */
    private Button cheatButton;
    /** Whether the day has a cheat meal. */
    private boolean cheatOn;
    /** The day of another cheat meal within its days, {@code null} when the day may have one. */
    private LocalDate cheatBlockedBy;
    /** The cheat meal that concerns the day, {@code null} when none. */
    private DiaryDayService.Cheat dayCheat;
    /** Marks the day as a holiday, or takes it back. */
    private Button holidayButton;
    /** The day's limit, and whether it is a holiday. */
    private DiaryDayService.DayLimit dayLimit = new DiaryDayService.DayLimit(null, false, false, null);
    /** Moves what the finished day left of its budget to the next day. */
    private Button savingButton;
    /** The calories saved around the day. */
    private DiaryDayService.Saving saving = DiaryDayService.Saving.NONE;
    /** Repays the debt of a cheat meal before the day early. */
    private Button repayButton;

    private LocalDate day;
    private LocalDate today;
    private boolean completed;
    /** The day shown is before the start of the tracking: shown as it was, not changed. */
    private boolean beforeStart;
    private UserSetting setting;
    // moves the diary from the day before to the new day when the day start passes, while the diary is on the page
    private Registration dayTurn;
    // shows what the user changed elsewhere (the phone, the API, another tab) while the diary is on the page
    private Registration dataChanges;
    private Map<Nutrient, Double> dayTotals = new EnumMap<>(Nutrient.class);
    private List<DiaryTable.Row> selectedRows = List.of();
    private String selectedBasis = "";
    // the day being evaluated, null when no evaluation runs
    private volatile LocalDate evaluating;

    public DiaryPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = Div.class),
                    @APILocals(name = "eat", type = Button.class),
                    @APILocals(name = "side", type = Div.class),
                    @APILocals(name = "content", type = Div.class),
                    @APILocals(name = "export", type = Button.class),
                    @APILocals(name = "selectionHeader", type = Div.class),
                    @APILocals(name = "selection", type = Div.class),
                    @APILocals(name = "main", type = Div.class)})
    @Override
    public Component create() throws Exception {
        Div layout = new Div();
        layout.addClassNames(NomdCssStyles.DIARY_PART, CssStyles.OVERFLOW_AUTO);
        layout.addAttachListener(e -> {
            if (dayTurn != null) {
                dayTurn.remove();
            }
            dayTurn = DayTurn.watch(e.getUI(), today,
                    () -> setting == null ? LocalDate.now() : setting.dayOf(LocalDateTime.now()), this::dayTurned);
            if (dataChanges != null) {
                dataChanges.remove();
            }
            dataChanges = DataChangesOnPage.listen(e.getUI(), currentUser.getId(), this::reload);
        });
        layout.addDetachListener(e -> {
            if (dayTurn != null) {
                dayTurn.remove();
                dayTurn = null;
            }
            if (dataChanges != null) {
                dataChanges.remove();
                dataChanges = null;
            }
        });
        table.create();
        table.setOnChanged(this::reload);
        table.setOnSelection(this::showSelection);
        if (workspace != null && workspace.opensFoods()) {
            table.setOnOpenFood(workspace::openFood);
        }
        info.setOnEvaluate(this::evaluate);
        info.setOnOpinion(this::writeOpinion);
        info.setOnWater(this::addWater, this::editWater);
        info.setOnWaterEstimate(this::estimateValues);
        info.setOnMicroEstimate(this::estimateMicro);
        calendar.create();
        // the calendar marks the days before the start of the tracking too: the diary shows them
        calendar.setLoader((from, to) -> trackingStart.everything(() -> new DiaryCalendar.Marks(
                new HashSet<>(diaryService.findLoggedDays(from, to)),
                new HashSet<>(diaryDayService.findCompletedDays(from, to)),
                planService.ofDays(from, to).stream().map(PlannedRecipe::getDay).collect(Collectors.toSet()))));
        calendar.setOnSelect(this::showDay);
        info.create();
        chat.create();
        chat.setContext(() -> day, this::selected);
        Button eat = new Button(loc.getValue(NM_L.LABEL_WHAT_TO_EAT), VaadinIcon.CUTLERY.create(),
                e -> new EatDialog(day, this::reload).open());
        Div side = new Div(calendar, eat, chat);
        side.addClassName(NomdCssStyles.DIARY_SIDE);
        toCook = new PlannedRecipes(loc.getValue(NM_L.LABEL_TO_COOK), true, this::reload);
        toCook.setOpenRecipe(workspace != null && workspace.opensFoods() ? workspace::openFood : null);
        Div content = new Div(createHeader(), toCook, table, info);
        content.addClassName(NomdCssStyles.DIARY_CONTENT);
        selectionTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        details.create();
        details.setOnOpen(this::showSources);
        label.setOnOpen(this::showSources);
        estimatedShare.addClassName(NomdCssStyles.NUTRIENT_ESTIMATED_SHARE);
        Button export = new Button(loc.getValue(NM_L.LABEL_EXPORT_FOR_LLM), VaadinIcon.CLIPBOARD_TEXT.create(),
                e -> new LlmExportDialog(day, selectedRows.isEmpty() ? table.getRoots() : selectedRows, selectedBasis)
                        .open());
        export.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        export.setTooltipText(loc.getValue(NM_L.MSG_LLM_EXPORT_TOOLTIP));
        Div selectionHeader = new Div(selectionTitle, export);
        selectionHeader.addClassName(NomdCssStyles.DIARY_SELECTION_HEADER);
        Div selection = new Div(selectionHeader, label, estimatedShare, details);
        selection.addClassName(NomdCssStyles.DIARY_SELECTION);
        content.add(selection, createDataSection());
        // the day on the left; the calendar and the chat on the right, in view while the day scrolls
        Div main = new Div(content, side);
        main.addClassName(NomdCssStyles.DIARY_MAIN);
        layout.add(main);
        setting = settingService.getOrCreate(UserSetting.class);
        // the day the diary was left on in this session (today when it was today)
        day = DiaryDayMemory.get(setting.dayOf(LocalDateTime.now()));
        load();
        return layout;
    }

    /** The day, the arrows to the days around it, Today, and finishing the day. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "previous", type = Button.class),
                    @APILocals(name = "next", type = Button.class),
                    @APILocals(name = "todayButton", type = Button.class),
                    @APILocals(name = "spacer", type = Span.class),
                    @APILocals(name = "search", type = Button.class),
                    @APILocals(name = "header", type = Div.class)})
    protected Component createHeader() {
        Button previous = new Button(VaadinIcon.ANGLE_LEFT.create(), e -> showDay(day.minusDays(1)));
        previous.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        previous.setTooltipText(loc.getValue(NM_L.LABEL_PREVIOUS_DAY));
        Button next = new Button(VaadinIcon.ANGLE_RIGHT.create(), e -> showDay(day.plusDays(1)));
        next.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        next.setTooltipText(loc.getValue(NM_L.LABEL_NEXT_DAY));
        dayTitle.addClassName(CssStyles.SECTION_TITLE);
        Button todayButton = new Button(loc.getValue(NM_L.LABEL_TODAY), e -> showDay(today));
        finishedBadge.setText(loc.getValue(NM_L.LABEL_FINISHED));
        finishedBadge.addClassName(NomdCssStyles.DIARY_FINISHED_BADGE);
        finishButton = new Button("", e -> toggleFinished());
        countryButton = new Button(VaadinIcon.GLOBE.create(), e -> openDayCountry());
        countryButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        countryButton.setTooltipText(loc.getValue(NM_L.LABEL_DAY_COUNTRY));
        countryButton.setAriaLabel(loc.getValue(NM_L.LABEL_DAY_COUNTRY));
        cheatButton = new Button(loc.getValue(NM_L.LABEL_CHEAT_MEAL), VaadinIcon.GIFT.create(), e -> toggleCheat());
        cheatButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        holidayButton = new Button(loc.getValue(NM_L.LABEL_HOLIDAY), VaadinIcon.SUN_O.create(), e -> toggleHoliday());
        holidayButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        repayButton = new Button(loc.getValue(NM_L.LABEL_CHEAT_REPAY), VaadinIcon.COIN_PILES.create(),
                e -> new CheatRepayDialog(day, dayCheat, this::reload).open());
        repayButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        savingButton = new Button(loc.getValue(NM_L.LABEL_SAVE_CALORIES), VaadinIcon.PIGGY_BANK_COIN.create(),
                e -> new SaveCaloriesDialog(day, saving, this::reload).open());
        savingButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Span spacer = new Span();
        spacer.addClassName(NomdCssStyles.DIARY_HEADER_SPACER);
        Button search = new Button(VaadinIcon.SEARCH.create(), e -> new DiarySearchDialog(today,
                setting.getMealGroups(), this::showDay).open());
        search.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        search.setTooltipText(loc.getValue(NM_L.LABEL_SEARCH_DIARY));
        search.setAriaLabel(loc.getValue(NM_L.LABEL_SEARCH_DIARY));
        Div header = new Div(previous, dayTitle, next, todayButton, spacer, search, holidayButton, cheatButton, repayButton, savingButton, countryButton,
                finishedBadge,
                finishButton);
        header.addClassName(NomdCssStyles.DIARY_HEADER);
        return header;
    }

    /** The export and import of the user's data file, folded away. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "upload", type = Upload.class),
                    @APILocals(name = "download", type = Anchor.class),
                    @APILocals(name = "content", type = Div.class),
                    @APILocals(name = "section", type = Details.class)})
    protected Component createDataSection() {
        Upload upload = new Upload(new InMemoryUploadHandler((metadata, data) -> importData(data)));
        upload.setAcceptedFileExtensions(".json");
        upload.setMaxFileSize(64 * 1024 * 1024);
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_IMPORT_DATA)));
        upload.setDropLabel(new Span());
        Anchor download = new Anchor(exportHandler(), "");
        download.getElement().setAttribute("download", true);
        download.add(new Button(loc.getValue(NM_L.LABEL_EXPORT_DATA)));
        importWarnings = new UnorderedList();
        importWarnings.setVisible(false);
        Div content = new Div(new Paragraph(loc.getValue(NM_L.MSG_DATA_TRANSFER_HINT)),
                new HorizontalLayout(upload, download), importWarnings);
        Details section = new Details(loc.getValue(NM_L.LABEL_YOUR_DATA), content);
        section.addClassName(NomdCssStyles.DIARY_DATA);
        return section;
    }

    /** The day start passed: a diary on the day that was today goes to the new one; any other day only learns the new today. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "before", type = LocalDate.class),
                    @APIParameter(name = "now", type = LocalDate.class)})
    private void dayTurned(LocalDate before, LocalDate now) {
        if (before.equals(day)) {
            day = now;
        }
        reload();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "shown", type = LocalDate.class)})
    private void showDay(LocalDate shown) {
        day = shown;
        reload();
        PageHistory.changed(PageHistory.Change.OPEN);
    }

    /** The day, none when it is today: the address of today shows the day that is today then. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Map.class))
    @Override
    public Map<String, String> location() {
        return day == null || day.equals(today) ? Map.of() : Map.of("day", day.toString());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "location", type = Map.class)},
            locals = {@APILocals(name = "text", type = String.class),
                      @APILocals(name = "shown", type = LocalDate.class)})
    @Override
    public void show(Map<String, String> location) {
        String text = location.getOrDefault("day", "");
        LocalDate shown = today;
        try {
            if (text.matches("\\d{4}-\\d{2}-\\d{2}")) {
                shown = LocalDate.parse(text);
            }
        } catch (DateTimeParseException e) {
            // no such day: today
        }
        if (!shown.equals(day)) {
            showDay(shown);
        }
    }

    /** The water bar's glass buttons: adds (or takes off) millilitres of the shown day's water. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ml", type = double.class)},
            locals = {@APILocals(name = "e", type = DiaryEntryService.DayCompletedException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void addWater(double ml) {
        try {
            diaryDayService.addWater(day, ml);
            reload();
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The water bar's menu: the foods of the shown day lacking most vitamins and minerals, to copy them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void estimateMicro() {
        try {
            new MicroEstimateDialog(nutrientEstimateService.microCandidates(diaryService.findDay(day)), this::reload)
                    .open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The water bar's menu: the foods of the shown day lacking water, fiber or sugars, to estimate them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void estimateValues() {
        try {
            new NutrientEstimateDialog(nutrientEstimateService.candidates(diaryService.findDay(day)), this::reload).open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The water bar's edit button: the dialog to enter the shown day's water. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void editWater() {
        try {
            new WaterDialog(day, diaryDayService.water(day).amount(), this::reload).open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void reload() {
        try {
            load();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * Shows the day. A day before the start of the tracking is read as if there were none and shown as it was, closed
     * as a finished day: the diary and its search reach back, the statistics and the assistant begin at the start.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "start", type = LocalDate.class)})
    private void load() throws Exception {
        setting = settingService.getOrCreate(UserSetting.class);
        today = setting.dayOf(LocalDateTime.now());
        LocalDate start = setting.getTrackingStart();
        beforeStart = start != null && day.isBefore(start);
        if (beforeStart) {
            trackingStart.everything(() -> {
                loadDay();
                return null;
            });
        } else {
            loadDay();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "dayRow", type = DiaryDay.class),
                    @APILocals(name = "entries", type = List.class),
                    @APILocals(name = "biometrics", type = List.class),
                    @APILocals(name = "exercises", type = List.class),
                    @APILocals(name = "exercise", type = Exercise.class),
                    @APILocals(name = "profile", type = EnergyProfileService.Profile.class),
                    @APILocals(name = "byGroup", type = List.class),
                    @APILocals(name = "categories", type = Map.class),
                    @APILocals(name = "root", type = DiaryTable.Row.class),
                    @APILocals(name = "byCategory", type = List.class),
                    @APILocals(name = "row", type = DiaryDay.class)})
    private void loadDay() throws Exception {
        DiaryDayMemory.set(day, today);
        completed = beforeStart || diaryService.isCompleted(day);
        dayCountry = dayCountryOf(day);
        DiaryDay dayRow = diaryDayService.findDay(day);
        cheatOn = dayRow != null && dayRow.isCheat();
        cheatBlockedBy = diaryDayService.cheatNear(day);
        dayCheat = diaryDayService.cheatFor(day);
        saving = diaryDayService.savingFor(day);
        // the stacks that log themselves are logged when their day is opened (not before it comes)
        if (!beforeStart) {
            stackService.logAutomatic(day, today);
        }
        List<DiaryEntry> entries = diaryService.findDay(day);
        List<Biometric> biometrics = biometricService.findDay(day);
        List<Exercise> exercises = exerciseService.findDays(day, day);
        table.show(day, completed, setting.getMealGroups(), setting.isPortionsFirst(), entries, biometrics, exercises,
                stackService.plannedOn(day));
        calendar.show(day, today);
        toCook.show(planned -> day.equals(planned.getDay()));
        double burned = 0;
        for (Exercise exercise : exercises) {
            burned += exercise.getEnergy();
        }
        EnergyProfileService.Profile profile = energyProfileService.profile();
        dayTotals = new EnumMap<>(Nutrient.class);
        List<DiaryInfoPanel.Share> byGroup = new ArrayList<>();
        Map<String, Double> categories = new LinkedHashMap<>();
        for (DiaryTable.Row root : table.getRoots()) {
            if (root.getKind() != DiaryTable.Kind.GROUP && root.getKind() != DiaryTable.Kind.SUPPLEMENTS) {
                continue;
            }
            root.getValues().forEach((nutrient, amount) -> dayTotals.merge(nutrient, amount, Double::sum));
            byGroup.add(new DiaryInfoPanel.Share(root.getName(), root.energy()));
            root.getChildren().forEach(row -> addCategories(row, categories));
        }
        List<DiaryInfoPanel.Share> byCategory = categories.entrySet().stream()
                .map(c -> new DiaryInfoPanel.Share(c.getKey(), c.getValue())).toList();
        dayLimit = diaryDayService.limitOn(day, burned, profile);
        info.show(DiaryInfoPanel.DayInfo.of(burned, dayLimit, dayTotals,
                byGroup, byCategory, entries.size(), completed, setting, diaryDayService.water(day),
                waterEstimateService.missingWater(entries), profile.dailyEnergy(), day, dayCheat, saving));
        info.showPlanned(entries);
        info.showOwn(day);
        showHeader();
        showSelection(List.of());
        chat.refreshModel();
        DiaryDay row = diaryDayService.findDay(day);
        info.showNote(row == null ? null : row.getAiNote(), row == null ? null : row.getAiNoteAt());
        info.showOpinion(row == null ? null : row.getOpinion());
        if (day.equals(evaluating)) {
            info.showEvaluating(loc.getValue(NM_L.MSG_EVALUATING));
        }
    }

    /** The energy of the row by the category of its food; a recipe opened by its ingredients' categories. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class),
                    @APIParameter(name = "categories", type = Map.class)},
            locals = {@APILocals(name = "category", type = String.class)})
    private void addCategories(DiaryTable.Row row, Map<String, Double> categories) {
        if (!row.getChildren().isEmpty()) {
            row.getChildren().forEach(child -> addCategories(child, categories));
            return;
        }
        if (row.getFood() == null) {
            // a stack not taken
            return;
        }
        String category = row.getFood().getCategory();
        if (category == null || category.isBlank()) {
            category = loc.getValue(NM_L.LABEL_UNCATEGORIZED);
        }
        categories.merge(category, row.energy(), Double::sum);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class)})
    private void showHeader() {
        String text = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(loc.getLocale()));
        dayTitle.setText(Character.toUpperCase(text.charAt(0)) + text.substring(1));
        finishedBadge.setVisible(completed);
        countryButton.setText(dayCountry == null ? "" : Countries.name(dayCountry, loc.getLocale()));
        finishButton.setText(loc.getValue(completed ? NM_L.LABEL_REOPEN_DAY : NM_L.LABEL_FINISH_DAY));
        finishButton.setIcon((completed ? VaadinIcon.UNLOCK : VaadinIcon.CHECK).create());
        finishButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
        // a day before the start of the tracking is only shown
        finishButton.setEnabled(!beforeStart);
        finishButton.setTooltipText(beforeStart ? loc.getValue(NM_L.MSG_BEFORE_TRACKING_START) : null);
        if (!completed) {
            finishButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        }
        // a holiday raises the limit to what the user burns: off when it would not
        holidayButton.setEnabled(!completed && (dayLimit.holiday() || dayLimit.holidayRaises()));
        holidayButton.setClassName(NomdCssStyles.DIARY_SAVING_ON, dayLimit.holiday());
        holidayButton.setTooltipText(loc.getValue(dayLimit.holiday() ? NM_L.MSG_HOLIDAY_ON_HINT
                : dayLimit.holidayRaises() ? NM_L.MSG_HOLIDAY_HINT : NM_L.MSG_HOLIDAY_NO_RAISE));
        // one cheat meal within its days: another near this day keeps it from having one
        cheatButton.setEnabled(!completed && (cheatOn || cheatBlockedBy == null));
        cheatButton.setClassName(NomdCssStyles.DIARY_CHEAT_ON, cheatOn);
        // a debt of a cheat meal before the day: repaid early, or the repayment changed
        repayButton.setVisible(dayCheat != null && !dayCheat.day().equals(day)
                && (dayCheat.remaining(day.minusDays(1)) > 0 || dayCheat.repaid(day) > 0));
        repayButton.setEnabled(!completed);
        // a finished today or yesterday with a part of its budget left; off when a day beside it saved calories
        savingButton.setVisible(!beforeStart && (saving.available() != null || saving.blockedBy() != null));
        savingButton.setEnabled(saving.available() != null);
        savingButton.setClassName(NomdCssStyles.DIARY_SAVING_ON, saving.moved() > 0);
        savingButton.setTooltipText(saving.blockedBy() == null ? loc.getValue(NM_L.MSG_SAVE_CALORIES_HINT)
                : loc.getValue(NM_L.ERROR_SAVING_BLOCKED).formatted(saving.blockedBy().format(
                        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale()))));
        cheatButton.setTooltipText(cheatOn ? loc.getValue(NM_L.MSG_CHEAT_ON_HINT)
                : cheatBlockedBy != null ? loc.getValue(NM_L.ERROR_CHEAT_BLOCKED).formatted(
                        cheatBlockedBy.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                                .withLocale(loc.getLocale())))
                : loc.getValue(NM_L.MSG_CHEAT_HINT));
    }

    /** Marks the day as a holiday, or takes it back. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = DiaryEntryService.DayCompletedException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void toggleHoliday() {
        try {
            diaryDayService.setHoliday(day, !dayLimit.holiday());
            load();
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Marks the day as a cheat meal, or takes it back. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = DiaryDayService.CheatActiveException.class),
                    @APILocals(name = "e", type = DiaryEntryService.DayCompletedException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void toggleCheat() {
        try {
            diaryDayService.setCheat(day, !cheatOn);
            load();
        } catch (DiaryDayService.CheatActiveException e) {
            Notification.warning(loc.getValue(NM_L.ERROR_CHEAT_BLOCKED).formatted(e.getOther()
                    .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale()))));
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The day's own country, {@code null} for where the user lives. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "of", type = LocalDate.class)},
            locals = {@APILocals(name = "row", type = DiaryDay.class)})
    private String dayCountryOf(LocalDate of) throws Exception {
        DiaryDay row = diaryDayService.findDay(of);
        return row == null ? null : row.getCountry();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void openDayCountry() {
        new DayCountryDialog(day, dayCountry, setting.getCountry(), () -> {
            try {
                load();
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        }).open();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void toggleFinished() {
        try {
            diaryDayService.setCompleted(day, !completed);
            load();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * The nutrients of the selected rows (a row under another selected one is counted once, with it), else of the
     * whole day.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "rows", type = List.class)},
            locals = {@APILocals(name = "basis", type = String.class),
                    @APILocals(name = "chosen", type = Set.class),
                    @APILocals(name = "row", type = DiaryTable.Row.class),
                    @APILocals(name = "template", type = LabelTemplate.class)})
    private void showSelection(List<DiaryTable.Row> rows) {
        selectedRows = List.copyOf(rows);
        selectedValues.clear();
        String basis;
        if (rows.isEmpty()) {
            selectedValues.putAll(dayTotals);
            basis = loc.getValue(NM_L.LABEL_WHOLE_DAY);
        } else {
            Set<DiaryTable.Row> chosen = new HashSet<>(rows);
            for (DiaryTable.Row row : rows) {
                if (!underChosen(row, chosen)) {
                    row.getValues().forEach((nutrient, amount) -> selectedValues.merge(nutrient, amount, Double::sum));
                }
            }
            basis = rows.size() == 1 ? rows.getFirst().getName()
                    : String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SELECTED_ITEMS), rows.size());
        }
        selectedBasis = basis;
        selectionTitle.setText(loc.getValue(NM_L.LABEL_CALORIES_AND_MACROS) + " · " + basis);
        LabelTemplate template = setting.getLabelTemplate();
        label.show(template, selectedValues, 1, basis);
        details.show(LabelItems.nutrientsOf(template), 1, basis);
        showEstimated(rows.isEmpty() ? table.getRoots() : rows);
    }

    /**
     * Says how much of the shown values the language model estimated (water, fiber, sugars of foods that lacked them),
     * "Estimated by AI: Fiber 6 g, Sugars 2 g"; hidden when none.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "rows", type = List.class)},
            locals = {@APILocals(name = "share", type = Map.class),
                    @APILocals(name = "chosen", type = Set.class),
                    @APILocals(name = "cache", type = Map.class),
                    @APILocals(name = "row", type = DiaryTable.Row.class),
                    @APILocals(name = "parts", type = List.class),
                    @APILocals(name = "shown", type = List.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "grams", type = Double.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void showEstimated(List<DiaryTable.Row> rows) {
        try {
            Map<Nutrient, Double> share = new EnumMap<>(Nutrient.class);
            Set<DiaryTable.Row> chosen = new HashSet<>(rows);
            Map<Long, Map<Nutrient, Double>> cache = new HashMap<>();
            for (DiaryTable.Row row : rows) {
                if (!underChosen(row, chosen)) {
                    addEstimated(row, share, cache);
                }
            }
            List<String> parts = new ArrayList<>();
            List<Nutrient> shown = new ArrayList<>(NutrientEstimateService.ESTIMABLE);
            shown.addAll(NutrientEstimateService.MICRO);
            for (Nutrient nutrient : shown) {
                Double grams = share.get(nutrient);
                if (grams != null && grams >= (NutrientEstimateService.ESTIMABLE.contains(nutrient) ? 0.05 : 0.0005)) {
                    parts.add(loc.getValue(nutrient.getLabel()) + " "
                            + NutrientFormat.format(grams, nutrient.getUnit().getSymbol(), loc.getLocale()));
                }
            }
            estimatedShare.setText(parts.isEmpty() ? "" : String.format(loc.getLocale(),
                    loc.getValue(NM_L.MSG_ESTIMATED_SHARE), String.join(", ", parts)));
            estimatedShare.setVisible(!parts.isEmpty());
        } catch (Exception e) {
            log.warn("Counting the estimated values failed", e);
            estimatedShare.setVisible(false);
        }
    }

    /** Adds the estimated grams of the row: a food's (a recipe's down to its foods) by its grams, a group's rows'. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = DiaryTable.Row.class),
                    @APIParameter(name = "share", type = Map.class),
                    @APIParameter(name = "cache", type = Map.class)},
            locals = {@APILocals(name = "grams", type = Double.class),
                    @APILocals(name = "child", type = DiaryTable.Row.class)})
    private void addEstimated(DiaryTable.Row row, Map<Nutrient, Double> share, Map<Long, Map<Nutrient, Double>> cache)
            throws Exception {
        if (row.getFood() != null) {
            Double grams = row.getGrams();
            if (grams != null && grams > 0) {
                nutrientEstimateService.estimatedPer100g(row.getFood(), cache)
                        .forEach((nutrient, per100) -> share.merge(nutrient, per100 * grams / 100.0, Double::sum));
            }
            return;
        }
        for (DiaryTable.Row child : row.getChildren()) {
            addEstimated(child, share, cache);
        }
    }

    /** Asks what the user has to say to the evaluator about the day, and evaluates it if they want. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void writeOpinion() {
        try {
            new OpinionDialog(day, this::reload, evaluating != null ? null : this::evaluate).open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Asks the language model to evaluate the day, in the background; the note shows when it answers. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "evaluated", type = LocalDate.class),
                    @APILocals(name = "selection", type = List.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void evaluate() {
        if (evaluating != null) {
            return;
        }
        try {
            AI ai = assistantService.model(AssistantTask.EVALUATION);
            if (ai == null) {
                Notification.warning(loc.getValue(NM_L.ERROR_NO_MODEL));
                return;
            }
            LocalDate evaluated = day;
            List<DiaryAssistantService.Selected> selection = selected();
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            evaluating = evaluated;
            info.showEvaluating(loc.getValue(NM_L.MSG_EVALUATING));
            Thread.ofVirtual().name("diary-evaluation")
                    .start(() -> runEvaluation(ai, evaluated, selection, ui, request));
        } catch (Exception e) {
            evaluating = null;
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ai", type = AI.class),
                    @APIParameter(name = "evaluated", type = LocalDate.class),
                    @APIParameter(name = "selection", type = List.class),
                    @APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "request", type = RequestAttributes.class)},
            locals = {@APILocals(name = "_", type = ThreadCopyRequestAttributes.InRequestScope.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "message", type = String.class),
                    @APILocals(name = "saved", type = DiaryDay.class),
                    @APILocals(name = "note", type = String.class),
                    @APILocals(name = "at", type = String.class)})
    private void runEvaluation(AI ai, LocalDate evaluated, List<DiaryAssistantService.Selected> selection, UI ui,
                               RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            try {
                assistantService.evaluate(ai, evaluated, selection,
                        (name, arguments) -> onPage(ui, evaluated, () -> info.showEvaluating(
                                loc.getValue(NM_L.MSG_EVALUATING_TOOL).formatted(DiaryAssistantService.describeCall(name, arguments)))),
                        ui::isClosing);
            } catch (CancellationException e) {
                // the page was closed
            } catch (Exception e) {
                log.warn("The evaluation of {} failed", evaluated, e);
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                onPage(ui, null, () -> Notification.error(loc.getValue(NM_L.ERROR_EVALUATION_FAILED).formatted(message)));
            }
            DiaryDay saved = diaryDayService.findDay(evaluated);
            String note = saved == null ? null : saved.getAiNote();
            String at = saved == null ? null : saved.getAiNoteAt();
            evaluating = null;
            onPage(ui, evaluated, () -> info.showNote(note, at));
        } catch (Exception e) {
            evaluating = null;
            log.error("The evaluation of {} failed", evaluated, e);
        }
    }

    /** Runs the change on the page while it is open and, when a day is given, shows that day. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "shown", type = LocalDate.class),
                    @APIParameter(name = "change", type = Runnable.class)})
    private void onPage(UI ui, LocalDate shown, Runnable change) {
        try {
            ui.access(() -> {
                if (shown == null || shown.equals(day)) {
                    change.run();
                }
                UIPushGuard.push(ui);
            });
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }

    /** The selected rows as the language model is told about them (a row under another selected one too). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            locals = {@APILocals(name = "list", type = List.class),
                    @APILocals(name = "row", type = DiaryTable.Row.class),
                    @APILocals(name = "parent", type = DiaryTable.Row.class),
                    @APILocals(name = "within", type = String.class)})
    private List<DiaryAssistantService.Selected> selected() {
        List<DiaryAssistantService.Selected> list = new ArrayList<>();
        for (DiaryTable.Row row : selectedRows) {
            DiaryTable.Row parent = row.getParent();
            String within = parent == null ? null : parent.getKind() == DiaryTable.Kind.GROUP
                    || parent.getKind() == DiaryTable.Kind.BIOMETRICS || parent.getKind() == DiaryTable.Kind.EXERCISES
                    || parent.getKind() == DiaryTable.Kind.SUPPLEMENTS ? parent.getName()
                    : parent.getKind() == DiaryTable.Kind.STACK ? "supplement stack " + parent.getName()
                    : parent.getKind() == DiaryTable.Kind.BUNDLE ? "the user's group of foods (one dish) "
                    + parent.getName() + " in " + (parent.getParent() == null ? "" : parent.getParent().getName())
                    : "ingredient of " + parent.getName();
            boolean food = row.getKind() == DiaryTable.Kind.ENTRY || row.getKind() == DiaryTable.Kind.INGREDIENT
                    || row.getKind() == DiaryTable.Kind.GROUP || row.getKind() == DiaryTable.Kind.STACK
                    || row.getKind() == DiaryTable.Kind.SUPPLEMENTS || row.getKind() == DiaryTable.Kind.BUNDLE;
            list.add(new DiaryAssistantService.Selected(row.getKind().name().toLowerCase(Locale.ROOT), row.getName(),
                    DiaryAssistantService.foodId(row.getFood()), row.getAmountText(), within,
                    food ? Map.copyOf(row.getValues()) : Map.of()));
        }
        return list;
    }

    /** Where the nutrient of the selected rows (else of the whole day) comes from, food by food. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class)},
            locals = {@APILocals(name = "chosen", type = Set.class),
                    @APILocals(name = "rows", type = List.class)})
    private void showSources(Nutrient nutrient) {
        Set<DiaryTable.Row> chosen = new HashSet<>(selectedRows);
        List<DiaryTable.Row> rows = selectedRows.isEmpty() ? table.getRoots()
                : selectedRows.stream().filter(row -> !underChosen(row, chosen)).toList();
        new NutrientSourcesDialog(nutrient, rows, selectedBasis).open();
    }

    private static boolean underChosen(DiaryTable.Row row, Set<DiaryTable.Row> chosen) {
        for (DiaryTable.Row parent = row.getParent(); parent != null; parent = parent.getParent()) {
            if (chosen.contains(parent)) {
                return true;
            }
        }
        return false;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "data", type = byte[].class)},
            locals = {@APILocals(name = "result", type = DataTransferService.Result.class),
                    @APILocals(name = "warning", type = String.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class),
                    @APILocals(name = "e", type = Exception.class)})
    protected void importData(byte[] data) {
        try {
            DataTransferService.Result result = dataTransferService.importData(new String(data, StandardCharsets.UTF_8));
            Notification.success(String.format(loc.getValue(NM_L.MSG_DATA_IMPORTED), result.created(), result.updated(),
                    result.days(), result.entries(), result.biometrics(), result.exercises(), result.targets(),
                    result.warnings().size()), Notification.DURATION_LONGER);
            importWarnings.removeAll();
            for (String warning : result.warnings()) {
                importWarnings.add(new ListItem(warning));
            }
            importWarnings.setVisible(!result.warnings().isEmpty());
            load();
        } catch (IllegalArgumentException e) {
            Notification.error(String.format(loc.getValue(NM_L.ERROR_DATA_IMPORT), e.getMessage()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The user's data file, written while it is downloaded. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DownloadHandler.class))
    protected DownloadHandler exportHandler() {
        return event -> {
            event.setFileName("nomd-" + java.time.LocalDate.now() + ".json");
            event.setContentType("application/json");
            try {
                event.getOutputStream().write(dataTransferService.exportData().getBytes(StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                throw e;
            } catch (Exception e) {
                throw new java.io.IOException(e);
            }
        };
    }

    /** The day shown again: the settings (groups, warnings) may have changed meanwhile. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void refresh() throws Exception {
        load();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabSwitched() throws Exception {
        load();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabClosed() throws Exception {
    }

}
