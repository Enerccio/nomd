package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A month of days, each marked when something was logged on it, when it was completed and when a recipe is to be
 * cooked on it; a click shows the day.
 * The arrows page through the months.
 */
@Configurable
@Extendable
public class DiaryCalendar extends Div {

    /** The marks of the days shown. */
    public record Marks(Set<LocalDate> logged, Set<LocalDate> completed, Set<LocalDate> cooking) {

        public Marks(Set<LocalDate> logged, Set<LocalDate> completed) {
            this(logged, completed, Set.of());
        }
    }

    /** Reads the marks of the days from and to (both included). */
    @FunctionalInterface
    public interface MarksLoader {
        Marks load(LocalDate from, LocalDate to) throws Exception;
    }

    @Autowired
    private Localization loc;

    private final Span title = new Span();
    private final Div days = new Div();
    private MarksLoader loader = (from, to) -> new Marks(Set.of(), Set.of());
    private Consumer<LocalDate> onSelect = day -> { };
    private YearMonth month = YearMonth.now();
    private LocalDate selected = LocalDate.now();
    private LocalDate today = LocalDate.now();

    public DiaryCalendar() {
        addClassName(NomdCssStyles.DIARY_CALENDAR);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DiaryCalendar.class),
            locals = {@APILocals(name = "previous", type = Button.class),
                    @APILocals(name = "next", type = Button.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "legend", type = Div.class)})
    public DiaryCalendar create() {
        Button previous = arrow(VaadinIcon.ANGLE_LEFT, -1);
        Button next = arrow(VaadinIcon.ANGLE_RIGHT, 1);
        title.addClassName(NomdCssStyles.DIARY_CALENDAR_TITLE);
        Div header = new Div(previous, title, next);
        header.addClassName(NomdCssStyles.DIARY_CALENDAR_HEADER);
        days.addClassName(NomdCssStyles.DIARY_CALENDAR_DAYS);
        Div legend = new Div(legendLine(NomdCssStyles.DIARY_CALENDAR_LOGGED, NM_L.LABEL_LOGGED),
                legendLine(NomdCssStyles.DIARY_CALENDAR_COMPLETED, NM_L.LABEL_FINISHED),
                legendLine(NomdCssStyles.DIARY_CALENDAR_COOKING, NM_L.LABEL_TO_COOK));
        legend.addClassName(NomdCssStyles.DIARY_CALENDAR_LEGEND);
        add(header, days, legend);
        return this;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "loader", type = DiaryCalendar.MarksLoader.class)})
    public void setLoader(MarksLoader loader) {
        this.loader = loader;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onSelect", type = Consumer.class)})
    public void setOnSelect(Consumer<LocalDate> onSelect) {
        this.onSelect = onSelect;
    }

    /** Shows the month of the day, the day selected. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "day", type = LocalDate.class),
                    @APIParameter(name = "today", type = LocalDate.class)})
    public void show(LocalDate day, LocalDate today) throws Exception {
        this.selected = day;
        this.today = today;
        this.month = YearMonth.from(day);
        render();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            parameters = {@APIParameter(name = "icon", type = VaadinIcon.class),
                    @APIParameter(name = "by", type = int.class)},
            locals = {@APILocals(name = "button", type = Button.class)})
    private Button arrow(VaadinIcon icon, int by) {
        Button button = new Button(icon.create(), e -> {
            month = month.plusMonths(by);
            try {
                render();
            } catch (Exception ex) {
                // the marks can't be read: the days stay without them
            }
        });
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        return button;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "markClass", type = String.class),
                    @APIParameter(name = "label", type = NM_L.class)},
            locals = {@APILocals(name = "mark", type = Span.class),
                    @APILocals(name = "line", type = Div.class)})
    private Div legendLine(String markClass, NM_L label) {
        Span mark = new Span();
        mark.addClassNames(NomdCssStyles.DIARY_CALENDAR_MARK, markClass);
        Div line = new Div(mark, new Span(loc.getValue(label)));
        line.addClassName(NomdCssStyles.DIARY_CALENDAR_LEGEND_LINE);
        return line;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class),
                    @APILocals(name = "firstDay", type = DayOfWeek.class),
                    @APILocals(name = "from", type = LocalDate.class),
                    @APILocals(name = "to", type = LocalDate.class),
                    @APILocals(name = "marks", type = DiaryCalendar.Marks.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "day", type = LocalDate.class),
                    @APILocals(name = "current", type = LocalDate.class),
                    @APILocals(name = "number", type = Span.class),
                    @APILocals(name = "mark", type = Span.class),
                    @APILocals(name = "marked", type = Div.class),
                    @APILocals(name = "cell", type = Div.class),
                    @APILocals(name = "cooking", type = Span.class)})
    private void render() throws Exception {
        String text = month.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, loc.getLocale()) + " " + month.getYear();
        title.setText(Character.toUpperCase(text.charAt(0)) + text.substring(1));
        days.removeAll();
        DayOfWeek firstDay = WeekFields.of(loc.getLocale()).getFirstDayOfWeek();
        LocalDate from = month.atDay(1).with(TemporalAdjusters.previousOrSame(firstDay));
        LocalDate to = from.plusDays(41);
        Marks marks = loader.load(from, to);
        for (int i = 0; i < 7; i++) {
            Span name = new Span(firstDay.plus(i).getDisplayName(TextStyle.SHORT_STANDALONE, loc.getLocale()));
            name.addClassName(NomdCssStyles.DIARY_CALENDAR_WEEKDAY);
            days.add(name);
        }
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            LocalDate current = day;
            Span number = new Span(String.valueOf(day.getDayOfMonth()));
            Span mark = new Span();
            mark.addClassName(NomdCssStyles.DIARY_CALENDAR_MARK);
            Div marked = new Div(mark);
            marked.addClassName(NomdCssStyles.DIARY_CALENDAR_MARKS);
            Div cell = new Div(number, marked);
            cell.addClassName(NomdCssStyles.DIARY_CALENDAR_DAY);
            if (!YearMonth.from(day).equals(month)) {
                cell.addClassName(NomdCssStyles.DIARY_CALENDAR_OUTSIDE);
            }
            if (marks.completed().contains(day)) {
                mark.addClassName(NomdCssStyles.DIARY_CALENDAR_COMPLETED);
                cell.getElement().setAttribute("title", loc.getValue(NM_L.LABEL_FINISHED));
            } else if (marks.logged().contains(day)) {
                mark.addClassName(NomdCssStyles.DIARY_CALENDAR_LOGGED);
                cell.getElement().setAttribute("title", loc.getValue(NM_L.LABEL_LOGGED));
            }
            if (marks.cooking().contains(day)) {
                Span cooking = new Span();
                cooking.addClassNames(NomdCssStyles.DIARY_CALENDAR_MARK, NomdCssStyles.DIARY_CALENDAR_COOKING);
                cooking.getElement().setAttribute("title", loc.getValue(NM_L.LABEL_TO_COOK));
                marked.add(cooking);
            }
            if (day.equals(today)) {
                cell.addClassName(NomdCssStyles.DIARY_CALENDAR_TODAY);
            }
            if (day.equals(selected)) {
                cell.addClassName(NomdCssStyles.DIARY_CALENDAR_SELECTED);
            }
            cell.addClickListener(e -> onSelect.accept(current));
            days.add(cell);
        }
    }
}
