package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.WaterTargets;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.github.enerccio.nomd.ui.components.FormulaField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;

/** Sets the water drunk on a day (millilitres): the amount the water bar's buttons do not reach, or a correction. */
@Configurable(preConstruction = true)
public class WaterDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryDayService dayService;

    private final LocalDate day;
    private final Runnable onSaved;
    private final FormulaField amount = new FormulaField();

    /**
     * @param current the ml drunk on the day now
     */
    public WaterDialog(LocalDate day, double current, Runnable onSaved) {
        this.day = day;
        this.onSaved = onSaved;
        setHeaderTitle(loc.getValue(NM_L.LABEL_ADD_WATER));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        amount.setLabel(loc.getValue(NM_L.LABEL_WATER_DRUNK));
        amount.setMin(0);
        amount.setMax(WaterTargets.LIMIT);
        amount.setStep(50);
        amount.setStepButtonsVisible(true);
        amount.setValue(current);
        amount.setWidthFull();
        add(amount);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        amount.focus();
    }

    private void save() {
        Double ml = amount.getValue();
        if (ml == null || ml < 0 || ml > WaterTargets.LIMIT) {
            amount.setInvalid(true);
            return;
        }
        try {
            dayService.setWater(day, ml);
            close();
            onSaved.run();
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(e.getMessage());
        } catch (IllegalArgumentException e) {
            Notification.error(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
