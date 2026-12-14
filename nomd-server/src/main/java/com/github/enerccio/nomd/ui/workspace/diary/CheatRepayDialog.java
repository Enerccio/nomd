package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.textfield.NumberField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;

/**
 * Repays the debt of a cheat meal early: the kcal taken off the day's budget on top of its share. It offers the whole
 * debt left before the day; the days after it pay the rest, or nothing once it is paid off.
 */
@Configurable(preConstruction = true)
public class CheatRepayDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryDayService dayService;

    private final LocalDate day;
    private final Runnable onSaved;
    private final NumberField amount = new NumberField();

    /**
     * @param cheat the cheat meal before the day that lowers its budget
     */
    public CheatRepayDialog(LocalDate day, DiaryDayService.Cheat cheat, Runnable onSaved) {
        this.day = day;
        this.onSaved = onSaved;
        setHeaderTitle(loc.getValue(NM_L.LABEL_CHEAT_REPAY));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        double share = cheat.deficit(day) - cheat.repaid(day);
        double left = cheat.remaining(day.minusDays(1));
        amount.setLabel(loc.getValue(NM_L.LABEL_CHEAT_REPAY_AMOUNT));
        amount.setSuffixComponent(new com.vaadin.flow.component.html.Span("kcal"));
        amount.setMin(0);
        amount.setMax(Math.max(0, Math.round(left - share)));
        amount.setStep(1);
        amount.setHelperText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_CHEAT_REPAY_HINT),
                NutrientFormat.format((double) Math.round(share), loc.getLocale()),
                NutrientFormat.format((double) Math.round(left), loc.getLocale())));
        // the amount repaid so far, else all of the debt the day's share leaves
        amount.setValue((double) Math.round(cheat.repaid(day) > 0 ? cheat.repaid(day) : Math.max(0, left - share)));
        amount.setWidthFull();
        add(amount);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, save);
        DialogShortcuts.submitWith(save);
        amount.focus();
    }

    private void save() {
        try {
            Double value = amount.getValue();
            dayService.setCheatRepay(day, value == null ? 0 : Math.max(0, value));
            close();
            onSaved.run();
        } catch (DiaryDayService.NoCheatDebtException e) {
            Notification.warning(loc.getValue(NM_L.ERROR_CHEAT_NO_DEBT));
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(e.getMessage());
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
