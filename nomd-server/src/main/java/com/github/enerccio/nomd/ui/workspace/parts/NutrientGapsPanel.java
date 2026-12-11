package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.select.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Arrays;
import java.util.List;

/**
 * The nutrients of the statistics: the gaps of the finished days of the last week (or two, or a month), each with the
 * foods the user already eats that would close it, and where a nutrient picked came from, food by food.
 */
@Configurable(preConstruction = true)
@Extendable
public class NutrientGapsPanel extends Div {

    /** The sources listed at most. */
    public static final int SOURCES = 20;

    @Autowired
    private Localization loc;

    @Autowired
    private StatisticsService statisticsService;

    private final Select<Integer> days = new Select<>();
    private final Paragraph summary = new Paragraph();
    private final Div gaps = new Div();
    private final ComboBox<Nutrient> nutrient = new ComboBox<>();
    private final Grid<StatisticsService.Source> sources = new Grid<>();
    private final Span noSources = new Span();
    private LocalDate today;

    public NutrientGapsPanel() {
        addClassNames(NomdCssStyles.STATISTICS_PART, NomdCssStyles.NUTRIENT_GAPS);
        days.setItems(7, 14, 30);
        days.setValue(7);
        days.setItemLabelGenerator(n -> loc.getValue(NM_L.MSG_LAST_DAYS).formatted(n));
        days.setAriaLabel(loc.getValue(NM_L.LABEL_NUTRIENT_GAPS));
        days.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                show();
            }
        });
        Span heading = new Span(loc.getValue(NM_L.LABEL_NUTRIENT_GAPS));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Div header = new Div(heading, days);
        header.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_NUTRIENT_GAPS_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        summary.addClassName(NomdCssStyles.DASHBOARD_HINT);
        gaps.addClassName(NomdCssStyles.GAP_LIST);
        Div gapCard = new Div(header, hint, summary, gaps);
        gapCard.addClassName(NomdCssStyles.STAT_CARD);

        Span sourcesHeading = new Span(loc.getValue(NM_L.LABEL_NUTRIENT_SOURCES));
        sourcesHeading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        nutrient.setItems(Arrays.stream(Nutrient.values()).filter(n -> n != Nutrient.ENERGY).toList());
        nutrient.setItemLabelGenerator(n -> loc.getValue(n.getLabel()));
        nutrient.setAriaLabel(loc.getValue(NM_L.LABEL_NUTRIENT_SOURCES));
        nutrient.setPlaceholder(loc.getValue(NM_L.LABEL_NUTRIENT));
        nutrient.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                showSources();
            }
        });
        Div sourcesHeader = new Div(sourcesHeading, nutrient);
        sourcesHeader.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        Paragraph sourcesHint = new Paragraph(loc.getValue(NM_L.MSG_NUTRIENT_SOURCES_HINT));
        sourcesHint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        sources.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        sources.setAllRowsVisible(true);
        sources.addColumn(source -> name(source.food())).setHeader(loc.getValue(NM_L.LABEL_FOOD)).setFlexGrow(1);
        sources.addColumn(source -> amount(nutrient.getValue(), source.amount()))
                .setHeader(loc.getValue(NM_L.LABEL_AMOUNT)).setAutoWidth(true).setFlexGrow(0);
        sources.addColumn(source -> percent(source.share())).setHeader(loc.getValue(NM_L.LABEL_SHARE))
                .setAutoWidth(true).setFlexGrow(0);
        sources.addColumn(source -> String.valueOf(source.days())).setHeader(loc.getValue(NM_L.LABEL_DAYS_EATEN))
                .setAutoWidth(true).setFlexGrow(0);
        noSources.addClassName(NomdCssStyles.STAT_EMPTY);
        Div sourcesCard = new Div(sourcesHeader, sourcesHint, sources, noSources);
        sourcesCard.addClassName(NomdCssStyles.STAT_CARD);
        add(gapCard, sourcesCard);
    }

    /** Shows the gaps and the sources of the days up to today. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "today", type = LocalDate.class)})
    public void load(LocalDate today) {
        this.today = today;
        show();
    }

    /** The gaps of the days chosen, then the sources of the nutrient picked (the first gap's, at first). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "result", type = StatisticsService.Gaps.class),
                    @APILocals(name = "format", type = DateTimeFormatter.class),
                    @APILocals(name = "gap", type = StatisticsService.Gap.class),
                    @APILocals(name = "e", type = Exception.class)})
    protected void show() {
        if (today == null) {
            return;
        }
        gaps.removeAll();
        try {
            StatisticsService.Gaps result = statisticsService.gaps(today, days.getValue());
            DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale());
            summary.setText(loc.getValue(NM_L.MSG_GAP_DAYS).formatted(result.finishedDays(), format.format(result.from()),
                    format.format(result.to())));
            if (result.finishedDays() < StatisticsService.GAP_MIN_DAYS) {
                gaps.add(empty(loc.getValue(NM_L.MSG_GAPS_NEED_DAYS).formatted(StatisticsService.GAP_MIN_DAYS)));
            } else if (result.gaps().isEmpty()) {
                gaps.add(empty(loc.getValue(NM_L.MSG_NO_GAPS)));
            }
            for (StatisticsService.Gap gap : result.gaps()) {
                gaps.add(gap(gap));
            }
            if (nutrient.getValue() == null && !result.gaps().isEmpty()) {
                nutrient.setValue(result.gaps().getFirst().nutrient());
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        showSources();
    }

    /** A gap: the nutrient, its average against the minimum, and the foods that would close it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "gap", type = StatisticsService.Gap.class)},
            locals = {@APILocals(name = "name", type = Span.class),
                    @APILocals(name = "value", type = Span.class),
                    @APILocals(name = "bar", type = ProgressBar.class),
                    @APILocals(name = "row", type = Div.class),
                    @APILocals(name = "list", type = Div.class),
                    @APILocals(name = "suggestion", type = StatisticsService.Suggestion.class),
                    @APILocals(name = "item", type = Div.class)})
    protected Div gap(StatisticsService.Gap gap) {
        Span name = new Span(loc.getValue(gap.nutrient().getLabel()));
        name.addClassName(NomdCssStyles.GAP_NAME);
        Span value = new Span(loc.getValue(NM_L.MSG_GAP_AVERAGE).formatted(amount(gap.nutrient(), gap.average()),
                amount(gap.nutrient(), gap.minimum()), percent(gap.average() / gap.minimum())));
        ProgressBar bar = new ProgressBar(0, 1, Math.max(0, Math.min(1, gap.average() / gap.minimum())));
        bar.addClassName(NomdCssStyles.GAP_BAR);
        Div row = new Div(name, value, bar);
        row.addClassName(NomdCssStyles.GAP_ROW);
        Div list = new Div();
        list.addClassName(NomdCssStyles.GAP_FOODS);
        if (gap.suggestions().isEmpty()) {
            list.add(new Span(loc.getValue(NM_L.MSG_GAP_NO_FOODS)));
        }
        for (StatisticsService.Suggestion suggestion : gap.suggestions()) {
            list.add(new Div(new Span(loc.getValue(NM_L.MSG_GAP_FOOD).formatted(name(suggestion.food()),
                    usual(suggestion.food(), suggestion.usual()), amount(gap.nutrient(), suggestion.amount()),
                    suggestion.days()))));
        }
        Div item = new Div(row, list);
        item.addClassName(NomdCssStyles.GAP_ITEM);
        return item;
    }

    /** The foods that gave the nutrient picked over the days chosen. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "list", type = List.class),
                    @APILocals(name = "e", type = Exception.class)})
    protected void showSources() {
        if (today == null || nutrient.getValue() == null) {
            sources.setItems(List.of());
            sources.setVisible(false);
            noSources.setText(loc.getValue(NM_L.MSG_PICK_NUTRIENT));
            noSources.setVisible(true);
            return;
        }
        try {
            List<StatisticsService.Source> list = statisticsService.sources(nutrient.getValue(),
                    today.minusDays(days.getValue() - 1L), today);
            sources.setItems(list.subList(0, Math.min(SOURCES, list.size())));
            sources.setVisible(!list.isEmpty());
            noSources.setText(loc.getValue(NM_L.MSG_NO_DATA_IN_RANGE));
            noSources.setVisible(list.isEmpty());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Span.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "span", type = Span.class)})
    protected Span empty(String text) {
        Span span = new Span(text);
        span.addClassName(NomdCssStyles.STAT_EMPTY);
        return span;
    }

    /** "40 g", "2 × 1 slice", "1 capsule". */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class),
                    @APIParameter(name = "usual", type = StatisticsService.Usual.class)},
            locals = {@APILocals(name = "amount", type = String.class)})
    protected String usual(Food food, StatisticsService.Usual usual) {
        String amount = NutrientFormat.format(usual.amount(), loc.getLocale());
        if (usual.portion() != null) {
            return usual.amount() == 1 ? usual.portion() : amount + " × " + usual.portion();
        }
        if (food.isPerUnit()) {
            return amount + " " + (food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName());
        }
        return amount + " g";
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "nutrient", type = Nutrient.class),
                    @APIParameter(name = "value", type = double.class)})
    protected String amount(Nutrient nutrient, double value) {
        return nutrient == null ? NutrientFormat.format(value, loc.getLocale())
                : NutrientFormat.format(value, nutrient.getUnit().getSymbol(), loc.getLocale());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "share", type = double.class)},
            locals = {@APILocals(name = "format", type = NumberFormat.class)})
    protected String percent(double share) {
        NumberFormat format = NumberFormat.getPercentInstance(loc.getLocale());
        format.setMaximumFractionDigits(0);
        return format.format(share);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)})
    protected String name(Food food) {
        return food.displayName(loc.getCurrentLanguage().code());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class))
    public Div getGaps() {
        return gaps;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Grid.class))
    public Grid<StatisticsService.Source> getSources() {
        return sources;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = ComboBox.class))
    public ComboBox<Nutrient> getNutrient() {
        return nutrient;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Select.class))
    public Select<Integer> getDays() {
        return days;
    }
}
