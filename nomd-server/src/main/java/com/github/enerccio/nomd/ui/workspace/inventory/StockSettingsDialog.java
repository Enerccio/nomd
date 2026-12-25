package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.textfield.IntegerField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The user's settings of the inventory: how many days ahead food is shown as ending soon, and who has photos read. */
@Configurable(preConstruction = true)
public class StockSettingsDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Autowired
    private StockService stockService;

    public StockSettingsDialog(Runnable onSaved) {
        setHeaderTitle(loc.getValue(NM_L.LABEL_INVENTORY_SETTINGS));
        IntegerField days = new IntegerField(loc.getValue(NM_L.LABEL_WARN_DAYS));
        days.setMin(0);
        days.setMax(60);
        days.setStepButtonsVisible(true);
        Checkbox read = new Checkbox(loc.getValue(NM_L.LABEL_READ_PHOTOS_ITSELF));
        Div hint = new Div(loc.getValue(NM_L.MSG_READ_PHOTOS_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        try {
            days.setValue(stockService.warnDays());
            read.setValue(settingService.getOrCreate(UserSetting.class).isStockPhotosRead());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        Div fields = new Div(days, read, hint);
        fields.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        add(fields);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> {
            if (days.getValue() == null || days.isInvalid()) {
                days.setInvalid(true);
                return;
            }
            try {
                UserSetting setting = settingService.getOrCreate(UserSetting.class);
                setting.setStockWarnDays(days.getValue());
                setting.setStockPhotosRead(read.getValue());
                settingService.save(setting);
                close();
                onSaved.run();
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        save.setThemeName("primary");
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save);
        DialogShortcuts.submitWith(save);
        setWidth("30em");
    }
}
