package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.NumberField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

/**
 * Saves calories: moves what a finished day left of its budget, or a part of it, to the budget of the next day. It
 * offers all of it; 0 takes it back.
 */
@Configurable(preConstruction = true)
public class SaveCaloriesDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryDayService dayService;

    private final LocalDate day;
    private final Runnable onSaved;
    private final NumberField amount = new NumberField();

    /**
     * @param saving the day's, with calories available
     */
    public SaveCaloriesDialog(LocalDate day, DiaryDayService.Saving saving, Runnable onSaved) {
        this.day = day;
        this.onSaved = onSaved;
        double available = Math.round(saving.available());
        setHeaderTitle(loc.getValue(NM_L.LABEL_SAVE_CALORIES));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        amount.setLabel(loc.getValue(NM_L.LABEL_SAVE_CALORIES_AMOUNT));
        amount.setSuffixComponent(new Span("kcal"));
        amount.setMin(0);
        amount.setMax(available);
        amount.setStep(1);
        amount.setHelperText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SAVE_CALORIES_DIALOG),
                NutrientFormat.format(available, loc.getLocale()),
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale()).format(day.plusDays(1))));
        amount.setValue(saving.moved() > 0 ? (double) Math.round(saving.moved()) : available);
        amount.setWidthFull();
        add(amount);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, save);
        DialogShortcuts.submitWith(save, amount);
        amount.focus();
    }

    private void save() {
        try {
            Double value = amount.getValue();
            dayService.setSavedEnergy(day, value == null ? 0 : Math.max(0, value));
            close();
            onSaved.run();
        } catch (DiaryDayService.SavingRefusedException e) {
            Notification.warning(e.getBlockedBy() == null ? loc.getValue(NM_L.ERROR_SAVING_REFUSED)
                    : loc.getValue(NM_L.ERROR_SAVING_BLOCKED).formatted(DateTimeFormatter
                            .ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale()).format(e.getBlockedBy())));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: types the amount and saves. */
    public void saveForTest(double kcal) {
        amount.setValue(kcal);
        save();
    }
}
