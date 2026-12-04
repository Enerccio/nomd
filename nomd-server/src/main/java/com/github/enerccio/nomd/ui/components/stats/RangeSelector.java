package com.github.enerccio.nomd.ui.components.stats;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Div;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

/**
 * The range of days of a graph: a choice of {@link StatRange}, with two date pickers for Custom. Tells when the days
 * change.
 */
public class RangeSelector extends Div {

    private final ComboBox<StatRange> range = new ComboBox<>();
    private final DatePicker from = new DatePicker();
    private final DatePicker to = new DatePicker();
    private final Supplier<LocalDate> today;
    private final Supplier<LocalDate> firstDay;
    private Runnable onChange = () -> { };

    /**
     * @param offered  the ranges to choose from
     * @param initial  the range chosen at first
     * @param today    the user's today
     * @param firstDay the first day with data, {@code null} without any
     */
    public RangeSelector(Localization loc, List<StatRange> offered, StatRange initial, Supplier<LocalDate> today,
                         Supplier<LocalDate> firstDay) {
        this.today = today;
        this.firstDay = firstDay;
        addClassName(NomdCssStyles.STAT_RANGE);
        range.setItems(offered);
        range.setItemLabelGenerator(r -> loc.getValue(r.getLabel()));
        range.setAriaLabel(loc.getValue(NM_L.LABEL_RANGE));
        range.setValue(initial);
        range.addValueChangeListener(e -> {
            if (e.getValue() == null) {
                range.setValue(e.getOldValue());
                return;
            }
            if (e.getValue() == StatRange.CUSTOM && e.getOldValue() != null && e.getOldValue() != StatRange.CUSTOM) {
                // the custom range starts as the one shown
                from.setValue(e.getOldValue().from(today.get(), firstDay.get()));
                to.setValue(e.getOldValue().to(today.get()));
            }
            showPickers();
            onChange.run();
        });
        from.setLabel(loc.getValue(NM_L.LABEL_FROM));
        to.setLabel(loc.getValue(NM_L.LABEL_TO));
        from.setLocale(loc.getLocale());
        to.setLocale(loc.getLocale());
        from.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                onChange.run();
            }
        });
        to.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                onChange.run();
            }
        });
        showPickers();
        add(range, from, to);
    }

    private void showPickers() {
        boolean custom = range.getValue() == StatRange.CUSTOM;
        from.setVisible(custom);
        to.setVisible(custom);
    }

    /** What to do when the days change. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    public StatRange getRange() {
        return range.getValue();
    }

    /** The first day shown. */
    public LocalDate getFrom() {
        if (range.getValue() == StatRange.CUSTOM) {
            LocalDate start = from.getValue() == null ? today.get() : from.getValue();
            LocalDate end = getTo();
            return start.isAfter(end) ? end : start;
        }
        return range.getValue().from(today.get(), firstDay.get());
    }

    /** The last day shown. */
    public LocalDate getTo() {
        if (range.getValue() == StatRange.CUSTOM) {
            return to.getValue() == null ? today.get() : to.getValue();
        }
        return range.getValue().to(today.get());
    }

    /** For tests: picks a range (and the days of a custom one). */
    public void select(StatRange picked, LocalDate customFrom, LocalDate customTo) {
        range.setValue(picked);
        if (picked == StatRange.CUSTOM) {
            from.setValue(customFrom);
            to.setValue(customTo);
            onChange.run();
        }
    }
}
