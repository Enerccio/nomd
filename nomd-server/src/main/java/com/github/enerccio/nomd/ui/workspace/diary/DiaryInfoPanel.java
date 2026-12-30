package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MacroTargets;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.service.OwnNutrientService;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.components.food.RingChart;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.markdown.Markdown;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Under the day's table: the energy eaten, burned, the budget and what is left; a bar of the energy and of each
 * macronutrient, warning outside the limits of the settings; a summary in words; the language model's note on the
 * day; the energy by diary group and by food category (recipes counted by their ingredients' categories).
 */
@Configurable
@Extendable
public class DiaryInfoPanel extends Div {

    /** The ml the water bar's drop-down adds besides the glass. */
    private static final double[] WATER_PRESETS = {100, 200, 330, 500, 750, 1000};

    /** The categories a ring shows on their own; the rest are folded together. */
    static final int MAX_SLICES = 7;

    /** A part of the day's energy: a group's, a food category's. */
    public record Share(String name, double energy) {
    }

    /**
     * What the panel shows.
     *
     * @param burned       kcal of the day's exercise
     * @param limit        the daily calorie limit, {@code null} when none is set
     * @param exerciseAdds whether the exercise adds to the budget
     * @param totals       the day's nutrients
     * @param byGroup      the energy of each group in the table's order (empty ones too)
     * @param byCategory   the energy of each food category
     * @param foods        how many entries the day has
     * @param water        the day's water against its goal, {@code null} for a panel without the water bar
     * @param waterEstimated the grams of water the day's foods without a water value have by difference
     *                       ({@code WaterEstimateService.missingWater}), shown as estimated in the water bar
     * @param day          the day shown
     * @param cheat        the cheat meal that concerns the day ({@code DiaryDayService.cheatFor}), {@code null} when none
     * @param saving       the calories saved around the day ({@code DiaryDayService.savingFor}), {@code null}: none
     * @param holiday      what the day's holiday adds to its limit, kcal (the limit counts it), {@code null}: no holiday
     */
    public record DayInfo(double burned, Double limit, boolean exerciseAdds, Map<Nutrient, Double> totals,
                          List<Share> byGroup, List<Share> byCategory, int foods, boolean completed,
                          UserSetting setting, DiaryDayService.Water water, double waterEstimated,
                          Double dailyEnergy, LocalDate day, DiaryDayService.Cheat cheat,
                          DiaryDayService.Saving saving, Double holiday) {

        public DayInfo {
            saving = saving == null ? DiaryDayService.Saving.NONE : saving;
        }

        /** A day that is no holiday. */
        public DayInfo(double burned, Double limit, boolean exerciseAdds, Map<Nutrient, Double> totals,
                       List<Share> byGroup, List<Share> byCategory, int foods, boolean completed,
                       UserSetting setting, DiaryDayService.Water water, double waterEstimated,
                       Double dailyEnergy, LocalDate day, DiaryDayService.Cheat cheat,
                       DiaryDayService.Saving saving) {
            this(burned, limit, exerciseAdds, totals, byGroup, byCategory, foods, completed, setting, water,
                    waterEstimated, dailyEnergy, day, cheat, saving, null);
        }

        /** The day with its limit, a holiday's too. */
        public static DayInfo of(double burned, DiaryDayService.DayLimit limit, Map<Nutrient, Double> totals,
                                 List<Share> byGroup, List<Share> byCategory, int foods, boolean completed,
                                 UserSetting setting, DiaryDayService.Water water, double waterEstimated,
                                 Double dailyEnergy, LocalDate day, DiaryDayService.Cheat cheat,
                                 DiaryDayService.Saving saving) {
            // a balance against the basal rate would call a holiday's budget a surplus
            Double energy = limit.holiday() && !setting.isComputeTdee() ? null : dailyEnergy;
            return new DayInfo(burned, limit.limit(), limit.exerciseAdds(), totals, byGroup, byCategory, foods, completed,
                    setting, water, waterEstimated, energy, day, cheat, saving,
                    !limit.holiday() ? null : limit.raise() == null ? 0 : limit.raise());
        }

        public double eaten() {
            return totals.getOrDefault(Nutrient.ENERGY, 0.0);
        }

        /**
         * The day's energy balance when the exercise does not add to the budget, kcal (positive: a deficit): the daily
         * energy (BMR, or TDEE) and the logged exercise (unless the TDEE's activity level counts it) less what was
         * eaten. An estimate; {@code null} without the daily energy or when the exercise adds to the budget (Left says
         * it then).
         */
        public Double net() {
            if (dailyEnergy == null || exerciseAdds) {
                return null;
            }
            return dailyEnergy + (EnergyProfileService.exerciseInDailyEnergy(setting) ? 0 : burned) - eaten();
        }

        /** The kcal the day may have (less what a cheat meal before takes off, plus what the day before saved), {@code null} without a limit. */
        public Double budget() {
            return limit == null ? null : limit + (exerciseAdds ? burned : 0) - cheatDeficit() + saving.received();
        }

        /** What a cheat meal before the day takes off its budget, kcal (0 on the cheat meal's own day and without one). */
        public double cheatDeficit() {
            return cheat == null ? 0 : cheat.deficit(day);
        }
    }

    @Autowired
    private Localization loc;

    @Autowired
    private NutrientTargetService targetService;

    @Autowired
    private OwnNutrientService ownNutrientService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.FoodService foodService;

    // whether the day shown is finished (a minimum warns only then)
    private boolean completed;

    private final Div tiles = new Div();
    private final Div bars = new Div();
    private final Div summary = new Div();
    private final RingChart groupRing = new RingChart();
    private final RingChart categoryRing = new RingChart();
    private final Button evaluate = new Button();
    private final Button opinion = new Button();
    private final Span opinionText = new Span();
    private final Span noteStatus = new Span();
    private final Markdown noteText = new Markdown();
    private Runnable onEvaluate = () -> { };
    private Runnable onOpinion = () -> { };
    private java.util.function.DoubleConsumer onWaterAdd = ml -> { };
    private Runnable onWaterEdit = () -> { };
    private Runnable onWaterEstimate;
    private Runnable onMicroEstimate;

    public DiaryInfoPanel() {
        addClassName(NomdCssStyles.DIARY_INFO);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryInfoPanel.class),
            locals = {@APILocals(name = "numbers", type = Div.class),
                    @APILocals(name = "note", type = Div.class),
                    @APILocals(name = "rings", type = Div.class)})
    public DiaryInfoPanel create() {
        tiles.addClassName(NomdCssStyles.DIARY_TILES);
        bars.addClassName(NomdCssStyles.DIARY_BARS);
        Div numbers = new Div(tiles, bars);
        numbers.addClassName(NomdCssStyles.DIARY_INFO_NUMBERS);
        summary.addClassName(NomdCssStyles.DIARY_SUMMARY);
        Div note = aiNote();
        Div rings = new Div(ring(groupRing, NM_L.LABEL_ENERGY_BY_GROUP), ring(categoryRing, NM_L.LABEL_ENERGY_BY_CATEGORY));
        rings.addClassName(NomdCssStyles.DIARY_RINGS);
        add(numbers, summary, note, rings);
        return this;
    }

    /** The condensed panel of the dashboard: the numbers, the bars and the summary, without the note and the rings. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryInfoPanel.class),
            locals = {@APILocals(name = "numbers", type = Div.class)})
    public DiaryInfoPanel createCompact() {
        addClassName(NomdCssStyles.DIARY_INFO_COMPACT);
        tiles.addClassName(NomdCssStyles.DIARY_TILES);
        bars.addClassName(NomdCssStyles.DIARY_BARS);
        Div numbers = new Div(tiles, bars);
        numbers.addClassName(NomdCssStyles.DIARY_INFO_NUMBERS);
        summary.addClassName(NomdCssStyles.DIARY_SUMMARY);
        add(numbers, summary);
        return this;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "chart", type = RingChart.class),
                    @APIParameter(name = "title", type = NM_L.class)},
            locals = {@APILocals(name = "heading", type = Span.class),
                    @APILocals(name = "box", type = Div.class)})
    private Div ring(RingChart chart, NM_L title) {
        Span heading = new Span(loc.getValue(title));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Div box = new Div(heading, chart);
        box.addClassName(NomdCssStyles.DIARY_RING);
        return box;
    }

    /** The language model's evaluation of the day: the note kept, the button that asks for a new one. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            locals = {@APILocals(name = "heading", type = Span.class),
                    @APILocals(name = "buttons", type = Div.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "box", type = Div.class)})
    private Div aiNote() {
        Span heading = new Span(loc.getValue(NM_L.LABEL_AI_NOTE));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        evaluate.setText(loc.getValue(NM_L.LABEL_EVALUATE));
        evaluate.setIcon(VaadinIcon.REFRESH.create());
        evaluate.addThemeVariants(ButtonVariant.LUMO_SMALL);
        evaluate.addClickListener(e -> onEvaluate.run());
        noteStatus.addClassName(NomdCssStyles.DIARY_NOTE_STATUS);
        opinion.setText(loc.getValue(NM_L.LABEL_MY_OPINION));
        opinion.setIcon(VaadinIcon.COMMENT_O.create());
        opinion.setTooltipText(loc.getValue(NM_L.MSG_OPINION_HINT));
        opinion.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        opinion.addClickListener(e -> onOpinion.run());
        opinionText.addClassName(NomdCssStyles.DIARY_NOTE_OPINION);
        Div buttons = new Div(opinion, evaluate);
        buttons.addClassName(NomdCssStyles.DIARY_NOTE_BUTTONS);
        Div header = new Div(heading, buttons);
        header.addClassName(NomdCssStyles.DIARY_NOTE_HEADER);
        noteText.addClassName(NomdCssStyles.DIARY_NOTE_TEXT);
        Div box = new Div(header, opinionText, noteStatus, noteText);
        box.addClassName(NomdCssStyles.DIARY_NOTE);
        showNote(null, null);
        showOpinion(null);
        return box;
    }

    /** What the My opinion button does. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onOpinion", type = Runnable.class)})
    public void setOnOpinion(Runnable onOpinion) {
        this.onOpinion = onOpinion;
    }

    /** Shows what the user told the evaluator about the day, {@code null} for nothing. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "opinion", type = String.class)})
    public void showOpinion(String opinion) {
        opinionText.setText(opinion == null || opinion.isBlank() ? ""
                : loc.getValue(NM_L.MSG_YOUR_OPINION).formatted(opinion));
    }

    /** What the Evaluate button does. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onEvaluate", type = Runnable.class)})
    public void setOnEvaluate(Runnable onEvaluate) {
        this.onEvaluate = onEvaluate;
    }

    /** What the water bar's buttons do: add (a negative amount takes off) millilitres, or ask for the day's amount. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onAdd", type = java.util.function.DoubleConsumer.class),
                    @APIParameter(name = "onEdit", type = Runnable.class)})
    public void setOnWater(java.util.function.DoubleConsumer onAdd, Runnable onEdit) {
        this.onWaterAdd = onAdd;
        this.onWaterEdit = onEdit;
    }

    /**
     * What estimating the missing values (water, fiber, sugars) of the day's foods does, offered in the water bar's
     * menu; {@code null} (the default): not offered.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onEstimate", type = Runnable.class)})
    public void setOnWaterEstimate(Runnable onEstimate) {
        this.onWaterEstimate = onEstimate;
    }

    /**
     * What copying the vitamins and minerals of the day's foods from measured foods does, offered in the water bar's
     * menu; {@code null} (the default): not offered.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onEstimate", type = Runnable.class)})
    public void setOnMicroEstimate(Runnable onEstimate) {
        this.onMicroEstimate = onEstimate;
    }

    /**
     * Shows the note on the day (Markdown) and when it was made (ISO date-time), or that there is none yet; the button
     * can be used again.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "note", type = String.class),
                    @APIParameter(name = "at", type = String.class)},
            locals = {@APILocals(name = "when", type = String.class),
                    @APILocals(name = "e", type = DateTimeParseException.class)})
    public void showNote(String note, String at) {
        evaluate.setEnabled(true);
        noteText.removeClassName(NomdCssStyles.DIARY_NOTE_EMPTY);
        if (note == null || note.isBlank()) {
            noteText.setContent(loc.getValue(NM_L.MSG_AI_NOTE_EMPTY));
            noteText.addClassName(NomdCssStyles.DIARY_NOTE_EMPTY);
            noteStatus.setText("");
            return;
        }
        noteText.setContent(note);
        String when = "";
        try {
            when = at == null ? "" : LocalDateTime.parse(at).format(DateTimeFormatter.ofLocalizedDateTime(
                    FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(loc.getLocale()));
        } catch (DateTimeParseException e) {
            when = at;
        }
        noteStatus.setText(when.isEmpty() ? "" : loc.getValue(NM_L.MSG_AI_NOTE_AT).formatted(when));
    }

    /** The evaluation is running: the button waits, the status says what the model is doing. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "status", type = String.class)})
    public void showEvaluating(String status) {
        evaluate.setEnabled(false);
        noteStatus.setText(status);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "info", type = DiaryInfoPanel.DayInfo.class)},
            locals = {@APILocals(name = "budget", type = Double.class),
                    @APILocals(name = "setting", type = UserSetting.class),
                    @APILocals(name = "targets", type = Map.class),
                    @APILocals(name = "target", type = MacroTargets.Target.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "below", type = Double.class)})
    public void show(DayInfo info) {
        completed = info.completed();
        Double budget = info.budget();
        tiles.removeAll();
        tiles.add(tile(NM_L.LABEL_EATEN, info.eaten(), null),
                tile(NM_L.LABEL_BURNED, info.burned(), null),
                tile(NM_L.LABEL_BUDGET, budget, null),
                tile(NM_L.LABEL_LEFT, budget == null ? null : budget - info.eaten(),
                        budget != null && info.eaten() > budget ? NomdCssStyles.DIARY_TILE_OVER : null));
        if (info.net() != null) {
            tiles.add(netTile(info.net()));
        }
        bars.removeAll();
        UserSetting setting = info.setting();
        bars.add(bar(loc.getValue(NM_L.LABEL_ENERGY), info.eaten(), "kcal",
                budget == null || setting.getEnergyWarnBelow() == null ? null : budget * setting.getEnergyWarnBelow() / 100,
                budget == null ? null : budget * setting.getEnergyWarnAbove() / 100, budget, 0));
        Map<Nutrient, MacroTargets.Target> targets = MacroTargets.of(setting, budget);
        // targets of their own: each bar reads against its target; amounts only: one scale, so the bars compare
        boolean ownScale = targets.values().stream().anyMatch(target -> target.target() != null);
        double scale = 0;
        if (!ownScale) {
            for (MacroTargets.Target target : targets.values()) {
                scale = Math.max(scale, Math.max(info.totals().getOrDefault(target.nutrient(), 0.0), Math.max(
                        target.below() == null ? 0 : target.below(), target.above() == null ? 0 : target.above())));
            }
        }
        for (MacroTargets.Target target : targets.values()) {
            Nutrient nutrient = target.nutrient();
            // a target from the budget is not missed before the day is finished: its lower line warns only then
            Double below = target.target() != null && !info.completed() ? null : target.below();
            bars.add(bar(loc.getValue(nutrient.getLabel()), info.totals().getOrDefault(nutrient, 0.0),
                    nutrient.getUnit().getSymbol(), below, target.above(), target.target(), scale, target.below()));
        }
        if (info.water() != null) {
            bars.add(waterBar(info));
        }
        upperLimits(info.totals());
        showSummary(info);
        showRing(groupRing, info.byGroup(), info.eaten(), false);
        showRing(categoryRing, info.byCategory(), info.eaten(), true);
    }

    /**
     * The water bar: the day's water against its goal (the lower line warns once the day is finished, as the macros'
     * targets), with a button for a glass more, one for a glass less and one to enter the amount; none of them on a
     * finished day.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "info", type = DiaryInfoPanel.DayInfo.class)},
            locals = {@APILocals(name = "water", type = DiaryDayService.Water.class),
                    @APILocals(name = "bar", type = Div.class),
                    @APILocals(name = "caption", type = Div.class),
                    @APILocals(name = "part", type = Component.class),
                    @APILocals(name = "fill", type = Component.class),
                    @APILocals(name = "segment", type = Div.class),
                    @APILocals(name = "known", type = Div.class),
                    @APILocals(name = "logged", type = Div.class),
                    @APILocals(name = "loggedText", type = String.class),
                    @APILocals(name = "foodText", type = String.class),
                    @APILocals(name = "glass", type = String.class),
                    @APILocals(name = "less", type = Button.class),
                    @APILocals(name = "more", type = Button.class),
                    @APILocals(name = "sizes", type = Button.class),
                    @APILocals(name = "menu", type = ContextMenu.class),
                    @APILocals(name = "edit", type = Button.class),
                    @APILocals(name = "button", type = Button.class),
                    @APILocals(name = "actions", type = Div.class)})
    private Div waterBar(DayInfo info) {
        DiaryDayService.Water water = info.water();
        double goal = water.goal().amount();
        // the water in the day's food and drinks (grams of the water nutrient, about as many ml) counts toward the goal
        // too: the bar's fill is the whole, its first part (the logged water) in the stronger color
        double food = Math.max(0, info.totals().getOrDefault(Nutrient.WATER, 0.0));
        // foods without a water value add theirs by difference, shown as estimated
        double estimated = Math.max(0, info.waterEstimated());
        double total = water.amount() + food + estimated;
        Div bar = bar(loc.getValue(NM_L.LABEL_WATER), total, "ml", info.completed() ? goal : null, null, goal, 0, goal);
        bar.addClassName(NomdCssStyles.DIARY_BAR_WATER);
        Div caption = null;
        if (food + estimated > 0) {
            for (Component part : bar.getChildren().toList()) {
                for (Component fill : part.getChildren().toList()) {
                    if (fill instanceof Div segment && segment.hasClassName(NomdCssStyles.DIARY_BAR_FILL)) {
                        segment.addClassName(NomdCssStyles.DIARY_BAR_FILL_FOOD);
                        if (estimated > 0) {
                            // the whole hatched, the known water (logged and in food) in front of it
                            segment.addClassName(NomdCssStyles.DIARY_BAR_FILL_ESTIMATED);
                            Div known = new Div();
                            known.addClassName(NomdCssStyles.DIARY_BAR_FILL_KNOWN);
                            known.setWidth(percent((water.amount() + food) / total));
                            segment.add(known);
                        }
                        Div logged = new Div();
                        logged.addClassName(NomdCssStyles.DIARY_BAR_FILL_LOGGED);
                        logged.setWidth(percent(water.amount() / total));
                        segment.add(logged);
                    }
                }
            }
            String loggedText = NutrientFormat.format((double) Math.round(water.amount()), "ml", loc.getLocale());
            String foodText = NutrientFormat.format((double) Math.round(food + estimated), "ml", loc.getLocale());
            caption = new Div(new Span(estimated > 0
                    ? String.format(loc.getLocale(), loc.getValue(NM_L.MSG_WATER_FOOD_ESTIMATED), loggedText, foodText,
                    NutrientFormat.format((double) Math.round(estimated), "ml", loc.getLocale()))
                    : String.format(loc.getLocale(), loc.getValue(NM_L.MSG_WATER_FOOD), loggedText, foodText)));
            caption.addClassName(NomdCssStyles.DIARY_BAR_STATUS);
            if (estimated > 0) {
                caption.getElement().setAttribute("title", loc.getValue(NM_L.MSG_WATER_FOOD_ESTIMATE_HINT));
            }
        }
        if (water.goal().automatic()) {
            bar.getElement().setAttribute("title", loc.getValue(NM_L.MSG_WATER_GOAL_AUTO));
        }
        String glass = NutrientFormat.format((double) Math.round(water.glass()), loc.getLocale());
        Button less = new Button(VaadinIcon.MINUS.create(), e -> onWaterAdd.accept(-water.glass()));
        less.setTooltipText(String.format(loc.getValue(NM_L.MSG_WATER_REMOVE_GLASS), glass));
        less.setEnabled(!info.completed() && water.amount() > 0);
        Button more = new Button("+" + glass + " ml", VaadinIcon.DROP.create(), e -> onWaterAdd.accept(water.glass()));
        more.setTooltipText(String.format(loc.getValue(NM_L.MSG_WATER_ADD_GLASS), glass));
        more.setEnabled(!info.completed());
        Button sizes = new Button(VaadinIcon.ANGLE_DOWN.create());
        sizes.setEnabled(!info.completed());
        ContextMenu menu = new ContextMenu(sizes);
        menu.setOpenOnClick(true);
        for (double preset : WATER_PRESETS) {
            if (Math.abs(preset - water.glass()) >= 1) {
                menu.addItem("+" + NutrientFormat.format(preset, loc.getLocale()) + " ml", e -> onWaterAdd.accept(preset));
            }
        }
        menu.addItem(loc.getValue(NM_L.MSG_WATER_ADD_OTHER),
                e -> new WaterAddDialog(water.glass(), false, water.amount(), onWaterAdd).open());
        menu.addItem(loc.getValue(NM_L.MSG_WATER_REMOVE_OTHER),
                e -> new WaterAddDialog(water.glass(), true, water.amount(), onWaterAdd).open()).setEnabled(water.amount() > 0);
        if (onWaterEstimate != null) {
            menu.addItem(loc.getValue(NM_L.MSG_ESTIMATE_DAY), e -> onWaterEstimate.run());
        }
        if (onMicroEstimate != null) {
            menu.addItem(loc.getValue(NM_L.MSG_MICRO_DAY), e -> onMicroEstimate.run());
        }
        sizes.setTooltipText(loc.getValue(NM_L.MSG_WATER_ADD_OTHER) + " / " + loc.getValue(NM_L.MSG_WATER_REMOVE_OTHER));
        Button edit = new Button(VaadinIcon.EDIT.create(), e -> onWaterEdit.run());
        edit.setTooltipText(loc.getValue(NM_L.MSG_WATER_EDIT));
        edit.setEnabled(!info.completed());
        for (Button button : List.of(less, more, sizes, edit)) {
            button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            button.getElement().setAttribute("aria-label", button.getTooltip() == null ? "" : button.getTooltip().getText());
        }
        Div actions = new Div(less, more, sizes, edit);
        actions.addClassName(NomdCssStyles.DIARY_BAR_ACTIONS);
        if (caption != null) {
            bar.add(caption);
        }
        bar.add(actions);
        return bar;
    }

    /** A warning under the bars when the day's food and supplements pass a nutrient's tolerable upper intake level. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "totals", type = Map.class)},
            locals = {@APILocals(name = "passed", type = List.class),
                    @APILocals(name = "target", type = NutrientTarget.class),
                    @APILocals(name = "amount", type = Double.class),
                    @APILocals(name = "unit", type = String.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "warning", type = Div.class)})
    private void upperLimits(Map<Nutrient, Double> totals) {
        List<String> passed = new ArrayList<>();
        try {
            for (NutrientTarget target : targetService.findTargets().values()) {
                Double amount = totals.get(target.getNutrient());
                if (target.getUpperLimit() != null && amount != null && amount > target.getUpperLimit()) {
                    String unit = target.getNutrient().getUnit().getSymbol();
                    passed.add(loc.getValue(target.getNutrient().getLabel()) + " "
                            + NutrientFormat.format(amount, unit, loc.getLocale()) + " / "
                            + NutrientFormat.format(target.getUpperLimit(), unit, loc.getLocale()));
                }
            }
        } catch (Exception e) {
            return;
        }
        if (!passed.isEmpty()) {
            Div warning = new Div(VaadinIcon.WARNING.create(), new Span(String.format(
                    loc.getValue(NM_L.MSG_UPPER_LIMITS_PASSED), String.join(", ", passed))));
            warning.addClassName(NomdCssStyles.DIARY_UPPER_WARNING);
            bars.add(warning);
        }
    }

    /** After {@link #show}: how many of the entries are planned and their energy, in the summary; nothing without any. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "entries", type = List.class)},
            locals = {@APILocals(name = "entry", type = DiaryEntry.class),
                    @APILocals(name = "kcal", type = Double.class),
                    @APILocals(name = "e", type = Exception.class)})
    public void showPlanned(List<DiaryEntry> entries) {
        try {
            int count = 0;
            double energy = 0;
            for (DiaryEntry entry : entries) {
                if (entry.isPlanned()) {
                    count++;
                    Double kcal = foodService.getEntryNutrients(entry).get(Nutrient.ENERGY);
                    energy += kcal == null ? 0 : kcal * entry.getFactor();
                }
            }
            if (count > 0) {
                summary.add(new Paragraph(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SUMMARY_PLANNED), count,
                        NutrientFormat.format((double) Math.round(energy), loc.getLocale()))));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * After {@link #show}: the user's own nutrients with a target, each a bar of the day's amount against its minimum
     * and maximum, and a warning for those past their upper limit.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "day", type = LocalDate.class)},
            locals = {@APILocals(name = "own", type = List.class),
                    @APILocals(name = "totals", type = Map.class),
                    @APILocals(name = "passed", type = List.class),
                    @APILocals(name = "nutrient", type = OwnNutrient.class),
                    @APILocals(name = "unit", type = String.class),
                    @APILocals(name = "warning", type = Div.class),
                    @APILocals(name = "e", type = Exception.class)})
    public void showOwn(java.time.LocalDate day) {
        try {
            List<OwnNutrient> own = ownNutrientService.findOwn();
            if (own.isEmpty()) {
                return;
            }
            Map<String, Double> totals = ownNutrientService.totals(day, day);
            List<String> passed = new ArrayList<>();
            for (OwnNutrient nutrient : own) {
                double amount = totals.getOrDefault(nutrient.getCode(), 0.0);
                String unit = nutrient.getUnit().getSymbol();
                if (nutrient.getMinimum() != null || nutrient.getMaximum() != null) {
                    bars.add(bar(nutrient.getName(), amount, unit, completed ? nutrient.getMinimum() : null,
                            nutrient.getMaximum(), nutrient.getMinimum() != null ? nutrient.getMinimum()
                                    : nutrient.getMaximum(), 0, nutrient.getMinimum()));
                }
                if (nutrient.getUpperLimit() != null && amount > nutrient.getUpperLimit()) {
                    passed.add(nutrient.getName() + " " + NutrientFormat.format(amount, unit, loc.getLocale()) + " / "
                            + NutrientFormat.format(nutrient.getUpperLimit(), unit, loc.getLocale()));
                }
            }
            if (!passed.isEmpty()) {
                Div warning = new Div(VaadinIcon.WARNING.create(), new Span(String.format(
                        loc.getValue(NM_L.MSG_UPPER_LIMITS_PASSED), String.join(", ", passed))));
                warning.addClassName(NomdCssStyles.DIARY_UPPER_WARNING);
                bars.add(warning);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "label", type = NM_L.class),
                    @APIParameter(name = "kcal", type = Double.class),
                    @APIParameter(name = "extraClass", type = String.class)},
            locals = {@APILocals(name = "value", type = Span.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "tile", type = Div.class)})
    private Div tile(NM_L label, Double kcal, String extraClass) {
        Span value = new Span(kcal == null ? "–" : NutrientFormat.format((double) Math.round(kcal), loc.getLocale()));
        value.addClassName(NomdCssStyles.DIARY_TILE_VALUE);
        Span name = new Span(loc.getValue(label));
        name.addClassName(NomdCssStyles.DIARY_TILE_NAME);
        Div tile = new Div(value, name);
        tile.addClassName(NomdCssStyles.DIARY_TILE);
        if (extraClass != null) {
            tile.addClassName(extraClass);
        }
        if (label == NM_L.LABEL_BUDGET && kcal == null) {
            tile.getElement().setAttribute("title", loc.getValue(NM_L.MSG_NO_DAILY_LIMIT));
        }
        return tile;
    }

    /** The day's deficit (or surplus) when the exercise does not add to the budget, approximate. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "net", type = double.class)},
            locals = {@APILocals(name = "tile", type = Div.class)})
    private Div netTile(double net) {
        Div tile = tile(net >= 0 ? NM_L.LABEL_DEFICIT : NM_L.LABEL_SURPLUS, Math.abs(net), NomdCssStyles.DIARY_TILE_NET);
        tile.getElement().setAttribute("title", loc.getValue(NM_L.MSG_NET_ENERGY_HINT));
        return tile;
    }

    /**
     * A bar of an amount against its limits: the track spans the largest of the scale given, the amount, the limits and
     * the target, a
     * line marks each limit, and outside them the bar turns to the warning color with an icon and the limit in words.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "amount", type = double.class),
                    @APIParameter(name = "unit", type = String.class),
                    @APIParameter(name = "below", type = Double.class),
                    @APIParameter(name = "above", type = Double.class),
                    @APIParameter(name = "target", type = Double.class),
                    @APIParameter(name = "scale", type = double.class)})
    private Div bar(String name, double amount, String unit, Double below, Double above, Double target, double scale) {
        return bar(name, amount, unit, below, above, target, scale, below);
    }

    /**
     * A bar whose lower line ({@code lowerMark}) is drawn while it does not warn yet ({@code below} null): a target from the
     * budget before the day is finished.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "amount", type = double.class),
                    @APIParameter(name = "unit", type = String.class),
                    @APIParameter(name = "below", type = Double.class),
                    @APIParameter(name = "above", type = Double.class),
                    @APIParameter(name = "target", type = Double.class),
                    @APIParameter(name = "scale", type = double.class),
                    @APIParameter(name = "lowerMark", type = Double.class)},
            locals = {@APILocals(name = "locale", type = Locale.class),
                    @APILocals(name = "label", type = Span.class),
                    @APILocals(name = "valueText", type = String.class),
                    @APILocals(name = "value", type = Span.class),
                    @APILocals(name = "head", type = Div.class),
                    @APILocals(name = "fill", type = Div.class),
                    @APILocals(name = "track", type = Div.class),
                    @APILocals(name = "limit", type = Double.class),
                    @APILocals(name = "mark", type = Div.class),
                    @APILocals(name = "bar", type = Div.class),
                    @APILocals(name = "icon", type = Icon.class),
                    @APILocals(name = "status", type = Span.class),
                    @APILocals(name = "line", type = Div.class)})
    private Div bar(String name, double amount, String unit, Double below, Double above, Double target, double scale,
                    Double lowerMark) {
        Locale locale = loc.getLocale();
        scale = Math.max(scale, Math.max(amount, Math.max(lowerMark == null ? 0 : lowerMark, Math.max(above == null ? 0 : above,
                target == null ? 0 : target))));
        scale = scale <= 0 ? 1 : scale * 1.05;
        boolean low = below != null && amount < below;
        boolean high = above != null && amount > above;
        Span label = new Span(name);
        label.addClassName(NomdCssStyles.DIARY_BAR_NAME);
        String valueText = NutrientFormat.format((double) Math.round(amount), unit, locale);
        if (target != null) {
            valueText += " / " + NutrientFormat.format((double) Math.round(target), unit, locale);
        }
        Span value = new Span(valueText);
        value.addClassName(NomdCssStyles.DIARY_BAR_VALUE);
        Div head = new Div(label, value);
        head.addClassName(NomdCssStyles.DIARY_BAR_HEAD);
        Div fill = new Div();
        fill.addClassName(NomdCssStyles.DIARY_BAR_FILL);
        if (low || high) {
            fill.addClassName(NomdCssStyles.DIARY_BAR_WARNING);
        }
        fill.setWidth(percent(amount / scale));
        Div track = new Div(fill);
        track.addClassName(NomdCssStyles.DIARY_BAR_TRACK);
        for (Double limit : new Double[]{lowerMark, above}) {
            if (limit != null) {
                Div mark = new Div();
                mark.addClassName(NomdCssStyles.DIARY_BAR_LIMIT);
                mark.getStyle().set("left", percent(limit / scale));
                track.add(mark);
            }
        }
        Div bar = new Div(head, track);
        bar.addClassName(NomdCssStyles.DIARY_BAR);
        if (low || high) {
            Icon icon = VaadinIcon.WARNING.create();
            icon.addClassName(NomdCssStyles.DIARY_BAR_ICON);
            Span status = new Span(String.format(locale, loc.getValue(low ? NM_L.MSG_BELOW_LIMIT : NM_L.MSG_ABOVE_LIMIT),
                    NutrientFormat.format((double) Math.round(low ? below : above), unit, locale)));
            Div line = new Div(icon, status);
            line.addClassName(NomdCssStyles.DIARY_BAR_STATUS);
            bar.add(line);
        }
        return bar;
    }

    private static String percent(double share) {
        return String.format(Locale.ROOT, "%.1f%%", Math.max(0, Math.min(1, share)) * 100);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "info", type = DiaryInfoPanel.DayInfo.class)},
            locals = {@APILocals(name = "locale", type = Locale.class),
                    @APILocals(name = "heading", type = Span.class),
                    @APILocals(name = "budget", type = Double.class),
                    @APILocals(name = "holiday", type = Paragraph.class),
                    @APILocals(name = "cheat", type = Paragraph.class)})
    private void showSummary(DayInfo info) {
        Locale locale = loc.getLocale();
        summary.removeAll();
        Span heading = new Span(loc.getValue(com.github.enerccio.llm.commons.loc.L.LABEL_SUMMARY));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        summary.add(heading);
        double protein = info.totals().getOrDefault(Nutrient.PROTEIN, 0.0) * 4;
        double carbs = info.totals().getOrDefault(Nutrient.CARBS, 0.0) * 4;
        double fat = info.totals().getOrDefault(Nutrient.FAT, 0.0) * 9;
        double alcohol = info.totals().getOrDefault(Nutrient.ALCOHOL, 0.0) * 7;
        double total = protein + carbs + fat + alcohol;
        summary.add(new Paragraph(String.format(locale, loc.getValue(NM_L.MSG_SUMMARY_FOODS), info.foods(),
                loc.getValue(info.completed() ? NM_L.MSG_SUMMARY_FINISHED : NM_L.MSG_SUMMARY_OPEN))));
        Double budget = info.budget();
        if (budget != null && budget > 0) {
            summary.add(new Paragraph(String.format(locale, loc.getValue(NM_L.MSG_SUMMARY_BUDGET),
                    NutrientFormat.format((double) Math.round(info.eaten()), locale),
                    NutrientFormat.format((double) Math.round(budget), locale),
                    Math.round(info.eaten() * 100 / budget))));
        }
        if (info.holiday() != null) {
            Paragraph holiday = new Paragraph(info.holiday() < 0.5 ? loc.getValue(NM_L.MSG_HOLIDAY_NO_RAISE)
                    : String.format(locale, loc.getValue(NM_L.MSG_HOLIDAY),
                    NutrientFormat.format((double) Math.round(info.holiday()), locale)));
            holiday.addClassName(NomdCssStyles.DIARY_SAVING_NOTE);
            summary.add(holiday);
        }
        Paragraph cheat = cheatNote(info);
        if (cheat != null) {
            summary.add(cheat);
        }
        if (info.limit() != null) {
            showSaving(info);
        }
        if (total > 0) {
            summary.add(new Paragraph(String.format(locale, loc.getValue(NM_L.MSG_SUMMARY_SPLIT),
                    Math.round(protein * 100 / total), Math.round(carbs * 100 / total),
                    Math.round(fat * 100 / total), Math.round(alcohol * 100 / total))));
        }
    }

    /**
     * The cheat meal that concerns the day: on its own day what it went over and what that takes off the next days, on
     * the days after it what it takes off this one; {@code null} when there is none or no limit.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Paragraph.class),
            parameters = {@APIParameter(name = "info", type = DiaryInfoPanel.DayInfo.class)},
            locals = {@APILocals(name = "cheat", type = DiaryDayService.Cheat.class),
                    @APILocals(name = "locale", type = Locale.class),
                    @APILocals(name = "dates", type = DateTimeFormatter.class),
                    @APILocals(name = "text", type = String.class),
                    @APILocals(name = "note", type = Paragraph.class)})
    private Paragraph cheatNote(DayInfo info) {
        DiaryDayService.Cheat cheat = info.cheat();
        if (cheat == null || info.limit() == null) {
            return null;
        }
        if (!cheat.day().equals(info.day()) && cheat.deficit(info.day()) < 0.5 && cheat.remaining(info.day()) > 0) {
            return null;   // a holiday: it pays nothing of the debt that is left
        }
        Locale locale = loc.getLocale();
        DateTimeFormatter dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
        String text;
        if (cheat.day().equals(info.day())) {
            text = String.format(locale, loc.getValue(NM_L.MSG_CHEAT_TODAY),
                    NutrientFormat.format((double) Math.round(cheat.over()), locale),
                    NutrientFormat.format((double) Math.round(cheat.perDay()), locale), dates.format(cheat.until()));
        } else if (cheat.deficit(info.day()) < 0.5) {
            text = String.format(locale, loc.getValue(NM_L.MSG_CHEAT_PAID), dates.format(cheat.day()));
        } else {
            text = String.format(locale, loc.getValue(NM_L.MSG_CHEAT_EARLIER), dates.format(cheat.day()),
                    NutrientFormat.format((double) Math.round(cheat.deficit(info.day())), locale),
                    dates.format(cheat.until()));
            if (cheat.repaid(info.day()) >= 0.5) {
                text += " " + String.format(locale, loc.getValue(NM_L.MSG_CHEAT_REPAID),
                        NutrientFormat.format((double) Math.round(cheat.repaid(info.day())), locale));
            }
        }
        Paragraph note = new Paragraph(text);
        note.addClassName(NomdCssStyles.DIARY_CHEAT_NOTE);
        return note;
    }

    /** The calories the day before saved for this day, and those this day saved for the next. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "info", type = DiaryInfoPanel.DayInfo.class)},
            locals = {@APILocals(name = "saving", type = DiaryDayService.Saving.class)})
    private void showSaving(DayInfo info) {
        DiaryDayService.Saving saving = info.saving();
        if (saving.received() >= 0.5) {
            summary.add(savingNote(NM_L.MSG_CALORIES_RECEIVED, saving.received(), info.day().minusDays(1)));
        }
        if (saving.moved() >= 0.5) {
            summary.add(savingNote(NM_L.MSG_CALORIES_SAVED, saving.moved(), info.day().plusDays(1)));
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Paragraph.class),
            parameters = {@APIParameter(name = "text", type = NM_L.class),
                    @APIParameter(name = "kcal", type = double.class),
                    @APIParameter(name = "other", type = LocalDate.class)},
            locals = {@APILocals(name = "locale", type = Locale.class),
                    @APILocals(name = "note", type = Paragraph.class)})
    private Paragraph savingNote(NM_L text, double kcal, LocalDate other) {
        Locale locale = loc.getLocale();
        Paragraph note = new Paragraph(String.format(locale, loc.getValue(text),
                NutrientFormat.format((double) Math.round(kcal), locale),
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(other)));
        note.addClassName(NomdCssStyles.DIARY_SAVING_NOTE);
        return note;
    }

    /**
     * The energy by group (each group keeps the color of its place) or by category (the largest first, those past
     * {@link #MAX_SLICES} folded into one gray slice).
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "chart", type = RingChart.class),
                    @APIParameter(name = "shares", type = List.class),
                    @APIParameter(name = "total", type = double.class),
                    @APIParameter(name = "byRank", type = boolean.class)},
            locals = {@APILocals(name = "shown", type = List.class),
                    @APILocals(name = "slices", type = List.class),
                    @APILocals(name = "legend", type = List.class),
                    @APILocals(name = "share", type = DiaryInfoPanel.Share.class),
                    @APILocals(name = "color", type = RingChart.Color.class)})
    private void showRing(RingChart chart, List<Share> shares, double total, boolean byRank) {
        List<Share> shown = new ArrayList<>(shares);
        if (byRank) {
            shown.sort((a, b) -> Double.compare(b.energy(), a.energy()));
        }
        List<RingChart.Slice> slices = new ArrayList<>();
        List<String> legend = new ArrayList<>();
        double rest = 0;
        for (int i = 0; i < shown.size(); i++) {
            Share share = shown.get(i);
            if (byRank && i >= MAX_SLICES) {
                rest += share.energy();
                continue;
            }
            if (share.energy() <= 0) {
                continue;
            }
            RingChart.Color color = RingChart.Color.series(i);
            slices.add(new RingChart.Slice(share.name(), share.energy(), color, true));
            legend.add(legendText(share.name(), share.energy(), total));
        }
        if (rest > 0) {
            slices.add(new RingChart.Slice(loc.getValue(NM_L.LABEL_OTHER_CATEGORIES), rest, RingChart.Color.NEUTRAL,
                    true));
            legend.add(legendText(loc.getValue(NM_L.LABEL_OTHER_CATEGORIES), rest, total));
        }
        chart.show(slices, NutrientFormat.format((double) Math.round(total), loc.getLocale()), "kcal", legend);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "energy", type = double.class),
                    @APIParameter(name = "total", type = double.class)})
    private String legendText(String name, double energy, double total) {
        return name + " · " + NutrientFormat.format((double) Math.round(energy), "kcal", loc.getLocale())
                + (total > 0 ? " · " + Math.round(energy * 100 / total) + " %" : "");
    }
}
