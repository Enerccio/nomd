package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.Countries;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;

/** Sets the country the user spent a day in, when not the one they live in; empty: where they live. */
@Configurable(preConstruction = true)
public class DayCountryDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryDayService dayService;

    private final LocalDate day;
    private final Runnable onSaved;
    private final ComboBox<String> country = new ComboBox<>();

    /**
     * @param current the day's own country, {@code null} for none
     * @param home    the country the user lives in, {@code null} when not set
     */
    public DayCountryDialog(LocalDate day, String current, String home, Runnable onSaved) {
        this.day = day;
        this.onSaved = onSaved;
        setHeaderTitle(loc.getValue(NM_L.LABEL_DAY_COUNTRY));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        country.setLabel(loc.getValue(NM_L.LABEL_DAY_COUNTRY));
        country.setItems(Countries.codes(loc.getLocale()));
        country.setItemLabelGenerator(code -> Countries.name(code, loc.getLocale()));
        country.setClearButtonVisible(true);
        country.setHelperText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_DAY_COUNTRY_HINT),
                home == null ? loc.getValue(NM_L.MSG_COUNTRY_NOT_SET) : Countries.name(home, loc.getLocale())));
        country.setValue(current);
        country.setWidthFull();
        add(country);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        country.focus();
    }

    private void save() {
        try {
            dayService.setCountry(day, country.getValue());
            close();
            onSaved.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: picks the country and saves. */
    public void saveForTest(String code) {
        country.setValue(code);
        save();
    }
}
