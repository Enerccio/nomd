package com.github.enerccio.nomd.ui.workspace.parts;

import com.vaadin.flow.shared.Registration;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.ui.DayTurn;
import com.github.enerccio.nomd.ui.DataChangesOnPage;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.ChartJs;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.ui.workspace.inventory.StockTexts;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.components.food.RingChart;
import com.github.enerccio.nomd.ui.components.stats.LineChart;
import com.github.enerccio.nomd.ui.components.stats.RangeSelector;
import com.github.enerccio.nomd.ui.components.stats.StatRange;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.nomd.ui.workspace.diary.BiometricDialog;
import com.github.enerccio.nomd.ui.workspace.diary.BiometricNames;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryEntryDialog;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryInfoPanel;
import com.github.enerccio.nomd.ui.workspace.diary.ExerciseDialog;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.github.enerccio.nomd.ui.workspace.diary.WaterDialog;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Map;

/**
 * The first page: today's food, measurement and exercise added in a click (food under Other), today's numbers and
 * summary as on the diary, the weight over this week, this month or all the time, and the streaks of days logged and
 * finished.
 */
@Configurable
@Extendable
public class DashboardPart implements WorkspaceComponent {

    /** The most foods the card Eat soon lists. */
    private static final int EAT_SOON = 8;

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    @Autowired
    private SettingService settingService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private WaterEstimateService waterEstimateService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private SupplementStackService stackService;

    @Autowired
    private StockService stockService;

    private final Workspace workspace;
    private final Span title = new Span();
    private final DiaryInfoPanel info = new DiaryInfoPanel();
    private final ChartJs weightChart = new ChartJs();
    private final Span weightEmpty = new Span();
    private final Div streaks = new Div();
    private final Div eatSoon = new Div();
    private Div eatSoonCard;
    private final Div actions = new Div();
    private RangeSelector weightRange;
    private LocalDate today;
    private LocalDate firstDay;
    private UserSetting setting;
    // shows what the user changed elsewhere (the phone, the API, another tab) while the dashboard is on the page
    private Registration dataChanges;
    // moves on to the new day when the user's day turns (the day start) while the dashboard is on the page
    private Registration dayTurn;

    public DashboardPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = Div.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "grid", type = Div.class)})
    @Override
    public Component create() throws Exception {
        Div layout = new Div();
        layout.addClassNames(NomdCssStyles.DASHBOARD_PART, CssStyles.OVERFLOW_AUTO);
        title.addClassName(CssStyles.SECTION_TITLE);
        Div header = new Div(title);
        header.addClassName(NomdCssStyles.DASHBOARD_HEADER);
        actions.addClassName(NomdCssStyles.DASHBOARD_ACTIONS);
        Span hint = new Span(loc.getValue(NM_L.MSG_QUICK_ADD_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        info.createCompact();
        info.setOnWater(this::addWater, this::editWater);
        Div grid = new Div(card(null, actions, hint, info), eatSoonCard(), weightCard(), streaksCard());
        grid.addClassName(NomdCssStyles.DASHBOARD_GRID);
        layout.add(header, grid);
        layout.addAttachListener(e -> {
            if (dataChanges != null) {
                dataChanges.remove();
            }
            dataChanges = DataChangesOnPage.listen(e.getUI(), currentUser.getId(), this::reload);
            if (dayTurn != null) {
                dayTurn.remove();
            }
            dayTurn = DayTurn.watch(e.getUI(), today,
                    () -> setting == null ? LocalDate.now() : setting.dayOf(LocalDateTime.now()),
                    (LocalDate before, LocalDate now) -> reload());
        });
        layout.addDetachListener(e -> {
            if (dataChanges != null) {
                dataChanges.remove();
                dataChanges = null;
            }
            if (dayTurn != null) {
                dayTurn.remove();
                dayTurn = null;
            }
        });
        load();
        return layout;
    }

    /** A box of the dashboard, with a heading when one is given. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "heading", type = Component.class),
                    @APIParameter(name = "content", type = Component[].class)},
            locals = {@APILocals(name = "card", type = Div.class)})
    protected Div card(Component heading, Component... content) {
        Div card = new Div();
        card.addClassName(NomdCssStyles.DASHBOARD_CARD);
        if (heading != null) {
            card.add(heading);
        }
        card.add(content);
        return card;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "heading", type = Span.class),
                    @APILocals(name = "header", type = Div.class)})
    protected Component weightCard() {
        Span heading = new Span(loc.getValue(NM_L.LABEL_WEIGHT));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        weightRange = new RangeSelector(loc, List.of(StatRange.CURRENT_WEEK, StatRange.THIS_MONTH, StatRange.ALL),
                StatRange.ALL, () -> today, () -> firstDay);
        weightRange.setOnChange(this::showWeight);
        Div header = new Div(heading, weightRange);
        header.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        weightChart.addClassName(NomdCssStyles.STAT_CHART);
        weightChart.setHeight("260px");
        weightEmpty.setText(loc.getValue(NM_L.MSG_NO_DATA_IN_RANGE));
        weightEmpty.addClassName(NomdCssStyles.STAT_EMPTY);
        return card(header, weightChart, weightEmpty);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "heading", type = Span.class)})
    protected Component streaksCard() {
        Span heading = new Span(loc.getValue(NM_L.LABEL_STREAKS));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        streaks.addClassName(NomdCssStyles.DIARY_TILES);
        return card(heading, streaks);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class)})
    private void load() throws Exception {
        setting = settingService.getOrCreate(UserSetting.class);
        today = setting.dayOf(LocalDateTime.now());
        // today's stacks that log themselves count in today's numbers
        stackService.logAutomatic(today, today);
        firstDay = statisticsService.firstDay();
        String text = today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(loc.getLocale()));
        title.setText(loc.getValue(NM_L.LABEL_TODAY) + " · " + text);
        boolean completed = diaryService.isCompleted(today);
        showActions(completed);
        showToday(completed);
        showWeight();
        showStreaks();
        showEatSoon();
    }

    /** Adding food, a measurement and exercise to today; not on a finished day. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "completed", type = boolean.class)},
            locals = {@APILocals(name = "food", type = Button.class),
                    @APILocals(name = "photo", type = Button.class),
                    @APILocals(name = "measurement", type = Button.class),
                    @APILocals(name = "exercise", type = Button.class),
                    @APILocals(name = "button", type = Button.class)})
    private void showActions(boolean completed) {
        actions.removeAll();
        Button food = new Button(loc.getValue(NM_L.LABEL_ADD_FOOD), VaadinIcon.CUTLERY.create(),
                e -> new DiaryEntryDialog(today, null, null, setting.isPortionsFirst(), this::reload).open());
        food.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button photo = new Button(loc.getValue(NM_L.LABEL_ADD_FROM_PHOTO), VaadinIcon.CAMERA.create(),
                e -> new PhotoLogDialog(today, null, this::reload).open());
        Button measurement = new Button(loc.getValue(NM_L.LABEL_ADD_BIOMETRIC), VaadinIcon.SCALE.create(),
                e -> new BiometricDialog(today, null, this::reload).open());
        Button exercise = new Button(loc.getValue(NM_L.LABEL_ADD_EXERCISE), VaadinIcon.HEART.create(),
                e -> new ExerciseDialog(today, null, this::reload).open());
        for (Button button : List.of(food, photo, measurement, exercise)) {
            button.setEnabled(!completed);
        }
        actions.add(food, photo, measurement, exercise);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "completed", type = boolean.class)},
            locals = {@APILocals(name = "totals", type = Map.class),
                    @APILocals(name = "exercise", type = Exercise.class),
                    @APILocals(name = "profile", type = EnergyProfileService.Profile.class),
                    @APILocals(name = "entries", type = List.class)})
    private void showToday(boolean completed) throws Exception {
        Map<Nutrient, Double> totals = diaryService.totals(today, today);
        double burned = 0;
        for (Exercise exercise : exerciseService.findDays(today, today)) {
            burned += exercise.getEnergy();
        }
        EnergyProfileService.Profile profile = energyProfileService.profile();
        List<DiaryEntry> entries = diaryService.findDay(today);
        info.show(new DiaryInfoPanel.DayInfo(burned, profile.limit(), profile.exerciseAddsToBudget(), totals, List.of(),
                List.of(), entries.size(), completed, setting, diaryDayService.water(today),
                waterEstimateService.missingWater(entries), profile.dailyEnergy(), today,
                diaryDayService.cheatFor(today), diaryDayService.savingFor(today)));
        info.showPlanned(entries);
        info.showOwn(today);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "chart", type = LineChart.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void showWeight() {
        try {
            LineChart chart = new LineChart(weightRange.getFrom(), weightRange.getTo(), loc.getLocale()).bridgeGaps()
                    .add(BiometricNames.name(loc, Biometric.WEIGHT), BiometricNames.unit(Biometric.WEIGHT),
                            RingChart.Color.SERIES_1.getFill(),
                            statisticsService.metricByDay(Biometric.WEIGHT, weightRange.getFrom(), weightRange.getTo()));
            weightChart.setVisible(chart.hasData());
            weightEmpty.setVisible(!chart.hasData());
            if (chart.hasData()) {
                weightChart.setChartConfig(chart.toJson());
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The food at home that ends soon or is past its date; hidden when there is none. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "heading", type = Span.class),
                    @APILocals(name = "all", type = Button.class),
                    @APILocals(name = "header", type = Div.class)})
    protected Component eatSoonCard() {
        Span heading = new Span(loc.getValue(NM_L.LABEL_EAT_SOON));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Button all = new Button(loc.getValue(NM_L.LABEL_INVENTORY),
                e -> workspace.show(Map.of(Workspace.VIEW, "inventory")));
        all.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div header = new Div(heading, all);
        header.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        eatSoon.addClassName(NomdCssStyles.STOCK_ROWS);
        eatSoonCard = card(header, eatSoon);
        return eatSoonCard;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "lots", type = List.class),
                    @APILocals(name = "lot", type = StockService.Lot.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "until", type = Span.class),
                    @APILocals(name = "row", type = Div.class)})
    private void showEatSoon() throws Exception {
        eatSoon.removeAll();
        List<StockService.Lot> lots = stockService.expiring();
        eatSoonCard.setVisible(!lots.isEmpty());
        for (StockService.Lot lot : lots.subList(0, Math.min(EAT_SOON, lots.size()))) {
            Span name = new Span(StockTexts.name(loc, lot.item()) + " · " + StockTexts.amount(loc, lot));
            Span until = new Span(StockTexts.until(loc, lot.item()));
            until.addClassNames(NomdCssStyles.STOCK_TAG, lot.item().isSpoiled(today) ? NomdCssStyles.STOCK_TAG_SPOILED
                    : NomdCssStyles.STOCK_TAG_SOON);
            Div row = new Div(name, until);
            row.addClassName(NomdCssStyles.STOCK_ROW);
            eatSoon.add(row);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "found", type = StatisticsService.Streaks.class)})
    private void showStreaks() throws Exception {
        StatisticsService.Streaks found = statisticsService.streaks(today);
        streaks.removeAll();
        streaks.add(tile(found.current(), NM_L.LABEL_STREAK_CURRENT), tile(found.longest(), NM_L.LABEL_STREAK_LONGEST),
                tile(found.logged(), NM_L.LABEL_DAYS_LOGGED), tile(found.finished(), NM_L.LABEL_DAYS_FINISHED),
                tile(found.finishedRun(), NM_L.LABEL_FINISHED_RUN));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "count", type = int.class),
                    @APIParameter(name = "label", type = NM_L.class)},
            locals = {@APILocals(name = "value", type = Span.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "tile", type = Div.class)})
    private Div tile(int count, NM_L label) {
        Span value = new Span(NutrientFormat.format((double) count, loc.getLocale()));
        value.addClassName(NomdCssStyles.DIARY_TILE_VALUE);
        Span name = new Span(loc.getValue(label));
        name.addClassName(NomdCssStyles.DIARY_TILE_NAME);
        Div tile = new Div(value, name);
        tile.addClassName(NomdCssStyles.DIARY_TILE);
        return tile;
    }

    /** The water bar's glass buttons: adds (or takes off) millilitres of today's water. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ml", type = double.class)},
            locals = {@APILocals(name = "e", type = DiaryEntryService.DayCompletedException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void addWater(double ml) {
        try {
            diaryDayService.addWater(today, ml);
            load();
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The water bar's edit button: the dialog to enter today's water. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void editWater() {
        try {
            new WaterDialog(today, diaryDayService.water(today).amount(), this::reload).open();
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

    /** For tests: the range of the weight graph. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = RangeSelector.class))
    public RangeSelector getWeightRange() {
        return weightRange;
    }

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
