package com.github.enerccio.nomd.ui.workspace.parts;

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
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientDetails;
import com.github.enerccio.nomd.ui.components.food.NutritionLabel;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryCalendar;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryInfoPanel;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryTable;
import com.vaadin.flow.component.Component;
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
import java.util.Map;
import java.util.Set;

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

    @Autowired
    private Localization loc;

    @Autowired
    private DataTransferService dataTransferService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private SettingService settingService;

    private UnorderedList importWarnings;

    private final Workspace workspace;
    private final DiaryTable table = new DiaryTable();
    private final DiaryCalendar calendar = new DiaryCalendar();
    private final DiaryInfoPanel info = new DiaryInfoPanel();
    private final NutritionLabel label = new NutritionLabel();
    private final Map<Nutrient, Double> selectedValues = new EnumMap<>(Nutrient.class);
    private final NutrientDetails details = new NutrientDetails(false, selectedValues);
    private final Span dayTitle = new Span();
    private final Span finishedBadge = new Span();
    private final Span selectionTitle = new Span();
    private Button finishButton;

    private LocalDate day;
    private LocalDate today;
    private boolean completed;
    private UserSetting setting;
    private Map<Nutrient, Double> dayTotals = new EnumMap<>(Nutrient.class);

    public DiaryPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = Div.class),
                    @APILocals(name = "main", type = Div.class),
                    @APILocals(name = "selection", type = Div.class)})
    @Override
    public Component create() throws Exception {
        Div layout = new Div();
        layout.addClassNames(NomdCssStyles.DIARY_PART, CssStyles.OVERFLOW_AUTO);
        table.create();
        table.setOnChanged(this::reload);
        table.setOnSelection(this::showSelection);
        calendar.create();
        calendar.setLoader((from, to) -> new DiaryCalendar.Marks(
                new HashSet<>(diaryService.findLoggedDays(from, to)),
                new HashSet<>(diaryDayService.findCompletedDays(from, to))));
        calendar.setOnSelect(this::showDay);
        info.create();
        Div main = new Div(table, calendar);
        main.addClassName(NomdCssStyles.DIARY_MAIN);
        selectionTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        details.create();
        Div selection = new Div(selectionTitle, label, details);
        selection.addClassName(NomdCssStyles.DIARY_SELECTION);
        layout.add(createHeader(), main, info, selection, createDataSection());
        setting = settingService.getOrCreate(UserSetting.class);
        day = setting.dayOf(LocalDateTime.now());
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
        Span spacer = new Span();
        spacer.addClassName(NomdCssStyles.DIARY_HEADER_SPACER);
        Div header = new Div(previous, dayTitle, next, todayButton, spacer, finishedBadge, finishButton);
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

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "shown", type = LocalDate.class)})
    private void showDay(LocalDate shown) {
        day = shown;
        reload();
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

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "entries", type = List.class),
                    @APILocals(name = "biometrics", type = List.class),
                    @APILocals(name = "exercises", type = List.class),
                    @APILocals(name = "exercise", type = Exercise.class),
                    @APILocals(name = "profile", type = EnergyProfileService.Profile.class),
                    @APILocals(name = "byGroup", type = List.class),
                    @APILocals(name = "categories", type = Map.class),
                    @APILocals(name = "root", type = DiaryTable.Row.class),
                    @APILocals(name = "byCategory", type = List.class)})
    private void load() throws Exception {
        setting = settingService.getOrCreate(UserSetting.class);
        today = setting.dayOf(LocalDateTime.now());
        completed = diaryService.isCompleted(day);
        List<DiaryEntry> entries = diaryService.findDay(day);
        List<Biometric> biometrics = biometricService.findDay(day);
        List<Exercise> exercises = exerciseService.findDays(day, day);
        table.show(day, completed, setting.getMealGroups(), setting.isPortionsFirst(), entries, biometrics, exercises);
        calendar.show(day, today);
        double burned = 0;
        for (Exercise exercise : exercises) {
            burned += exercise.getEnergy();
        }
        EnergyProfileService.Profile profile = energyProfileService.profile();
        dayTotals = new EnumMap<>(Nutrient.class);
        List<DiaryInfoPanel.Share> byGroup = new ArrayList<>();
        Map<String, Double> categories = new LinkedHashMap<>();
        for (DiaryTable.Row root : table.getRoots()) {
            if (root.getKind() != DiaryTable.Kind.GROUP) {
                continue;
            }
            root.getValues().forEach((nutrient, amount) -> dayTotals.merge(nutrient, amount, Double::sum));
            byGroup.add(new DiaryInfoPanel.Share(root.getName(), root.energy()));
            root.getChildren().forEach(row -> addCategories(row, categories));
        }
        List<DiaryInfoPanel.Share> byCategory = categories.entrySet().stream()
                .map(c -> new DiaryInfoPanel.Share(c.getKey(), c.getValue())).toList();
        info.show(new DiaryInfoPanel.DayInfo(burned, profile.limit(), profile.exerciseAddsToBudget(), dayTotals,
                byGroup, byCategory, entries.size(), completed, setting));
        showHeader();
        showSelection(List.of());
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
        finishButton.setText(loc.getValue(completed ? NM_L.LABEL_REOPEN_DAY : NM_L.LABEL_FINISH_DAY));
        finishButton.setIcon((completed ? VaadinIcon.UNLOCK : VaadinIcon.CHECK).create());
        finishButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
        if (!completed) {
            finishButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        }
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
        selectionTitle.setText(loc.getValue(NM_L.LABEL_CALORIES_AND_MACROS) + " · " + basis);
        LabelTemplate template = setting.getLabelTemplate();
        label.show(template, selectedValues, 1, basis);
        details.show(LabelItems.nutrientsOf(template), 1, basis);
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
