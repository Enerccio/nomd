package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.timepicker.TimePicker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;

/** Records a measurement on the day: the metric, its value in the metric's unit and the time. */
@Configurable
@Extendable
public class BiometricDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private BiometricService biometricService;

    private final LocalDate day;
    private final Runnable onSaved;
    private final Select<String> metric = new Select<>();
    private final NumberField value = new NumberField();
    private final TimePicker time = new TimePicker();
    private final Span unit = new Span();

    public BiometricDialog(LocalDate day, Runnable onSaved) {
        this.day = day;
        this.onSaved = onSaved;
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "row", type = Div.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "cancel", type = Button.class)})
    private void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_ADD_BIOMETRIC));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        metric.setLabel(loc.getValue(NM_L.LABEL_METRIC));
        metric.setItems(new ArrayList<>(BiometricNames.METRICS.keySet()));
        metric.setItemLabelGenerator(code -> BiometricNames.name(loc, code));
        metric.addValueChangeListener(e -> unit.setText(BiometricNames.unit(e.getValue())));
        value.setLabel(loc.getValue(NM_L.LABEL_VALUE));
        value.setSuffixComponent(unit);
        time.setLabel(loc.getValue(NM_L.LABEL_TIME));
        time.setStep(Duration.ofMinutes(5));
        time.setValue(LocalDate.now().equals(day) ? LocalTime.now().withSecond(0).withNano(0) : LocalTime.NOON);
        metric.setValue(com.github.enerccio.nomd.domain.model.impl.Biometric.WEIGHT);
        Div row = new Div(metric, value, time);
        row.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        add(row);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, save);
        value.focus();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "at", type = LocalTime.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        if (metric.getValue() == null || value.getValue() == null) {
            value.setInvalid(value.getValue() == null);
            return;
        }
        LocalTime at = time.getValue() == null ? LocalTime.NOON : time.getValue();
        try {
            biometricService.record(metric.getValue(), value.getValue(), BiometricNames.unit(metric.getValue()),
                    Date.from(day.atTime(at).atZone(ZoneId.systemDefault()).toInstant()));
            close();
            onSaved.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
