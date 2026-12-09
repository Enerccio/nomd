package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.WaterTargets;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.github.enerccio.nomd.ui.components.FormulaField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.function.DoubleConsumer;

/**
 * Asks for an amount of water (millilitres) to add to the day or to take off it: the water bar's way to a bottle or a sip the
 * buttons do not match, and to undo a mistake.
 */
@Configurable(preConstruction = true)
public class WaterAddDialog extends Dialog {

    @Autowired
    private Localization loc;

    private final DoubleConsumer onChange;
    private final boolean remove;
    private final double max;
    private final FormulaField amount = new FormulaField();

    /**
     * @param initial  the ml offered first (the glass, at most what can be taken off)
     * @param remove   whether the ml are taken off the day (up to what is logged) instead of added to it
     * @param logged   the ml logged on the day now
     * @param onChange what changes the day's water by the ml given (negative for a removal)
     */
    public WaterAddDialog(double initial, boolean remove, double logged, DoubleConsumer onChange) {
        this.onChange = onChange;
        this.remove = remove;
        this.max = remove ? Math.min(logged, WaterTargets.LIMIT) : WaterTargets.LIMIT;
        setHeaderTitle(loc.getValue(remove ? NM_L.LABEL_REMOVE_WATER : NM_L.LABEL_ADD_WATER));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        amount.setLabel(loc.getValue(remove ? NM_L.LABEL_WATER_TO_REMOVE : NM_L.LABEL_WATER_TO_ADD));
        amount.setMin(1);
        amount.setMax(max);
        amount.setValue(Math.min(initial, max));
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
        if (ml == null || ml < 1 || ml > max) {
            amount.setInvalid(true);
            return;
        }
        close();
        onChange.accept(remove ? -ml : ml);
    }
}
