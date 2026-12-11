package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.traits.APIParameter;
import com.github.enerccio.llm.commons.domain.traits.APILocals;
import com.github.enerccio.llm.commons.domain.traits.APIReturn;
import com.github.enerccio.llm.commons.domain.traits.PublicAPI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.Extendable;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryDayMemory;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryEntryDialog;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * The weighing calculator: a piece of kitchenware (or none), what the scale shows with it, its lid or not, and what the
 * food weighs. The food's weight can be logged (any food, in grams, on the day the diary is on) or set as what is left of
 * a stored recipe, which is then in that piece (food moved into another box and weighed there).
 */
@Configurable(preConstruction = true)
@Extendable
public class WeighingDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private SettingService settingService;

    private final Runnable onChanged;
    private final ComboBox<Cookware> piece = new ComboBox<>();
    private final FormulaField scale = new FormulaField();
    private final Checkbox lid = new Checkbox();
    private final Span result = new Span();
    private final Select<Batch> stored = new Select<>();
    private final Button setLeft = new Button();
    private final Button log = new Button();

    public WeighingDialog(Runnable onChanged) {
        this.onChanged = onChanged;
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "storedRow", type = Div.class),
                    @APILocals(name = "fields", type = Div.class),
                    @APILocals(name = "open", type = List.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_WEIGHING_CALCULATOR));
        piece.setLabel(loc.getValue(NM_L.LABEL_CONTAINER));
        piece.setItemLabelGenerator(Cookware::getName);
        piece.setClearButtonVisible(true);
        piece.setPlaceholder(loc.getValue(NM_L.LABEL_NO_CONTAINER));
        piece.setWidthFull();
        scale.setLabel(loc.getValue(NM_L.LABEL_WEIGHT_ON_SCALE));
        scale.setMin(0);
        scale.setSuffixComponent(new Span("g"));
        lid.setLabel(loc.getValue(NM_L.LABEL_WITH_LID));
        lid.setVisible(false);
        result.addClassName(NomdCssStyles.WEIGHING_RESULT);
        piece.addValueChangeListener(e -> {
            lid.setVisible(e.getValue() != null && e.getValue().getLidWeight() != null);
            show();
        });
        scale.addValueChangeListener(e -> show());
        lid.addValueChangeListener(e -> show());

        log.setText(loc.getValue(NM_L.LABEL_LOG_FOOD));
        log.setIcon(VaadinIcon.PLUS.create());
        log.addClickListener(e -> logIt());
        stored.setLabel(loc.getValue(NM_L.LABEL_SET_LEFT_OF));
        stored.setItemLabelGenerator(batch -> batch.getRecipe().displayName(loc.getCurrentLanguage().code()));
        setLeft.setText(loc.getValue(NM_L.LABEL_SET_LEFT));
        setLeft.addClickListener(e -> setLeft());
        Div storedRow = new Div(stored, setLeft);
        storedRow.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        Div fields = new Div(piece, scale, lid, result, log, storedRow);
        fields.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        add(fields);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        setWidth("28em");
        try {
            piece.setItems(cookwareService.findPieces());
            List<Batch> open = batchService.findOpen().stream().filter(b -> !b.getRecipe().isDeleted()).toList();
            stored.setItems(open);
            storedRow.setVisible(!open.isEmpty());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        show();
    }

    /** What the food weighs: the scale less the piece (and its lid); {@code null} without a reading. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class),
            locals = {@APILocals(name = "chosen", type = Cookware.class)})
    private Double net() {
        if (scale.getValue() == null) {
            return null;
        }
        Cookware chosen = piece.getValue();
        return chosen == null ? Math.max(0, scale.getValue()) : chosen.netWeight(scale.getValue(), lid.getValue());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "net", type = Double.class)})
    private void show() {
        Double net = net();
        result.setText(net == null ? "" : loc.getValue(NM_L.MSG_FOOD_WEIGHS)
                .formatted(NutrientFormat.format(net, "g", loc.getLocale())));
        log.setEnabled(net != null && net > 0);
        setLeft.setEnabled(net != null);
    }

    /** Logs the food's weight: the diary's dialog for the day the diary is on, in grams. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "net", type = Double.class),
                    @APILocals(name = "setting", type = UserSetting.class),
                    @APILocals(name = "day", type = LocalDate.class),
                    @APILocals(name = "dialog", type = DiaryEntryDialog.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void logIt() {
        Double net = net();
        if (net == null || net <= 0) {
            return;
        }
        try {
            UserSetting setting = settingService.getOrCreate(UserSetting.class);
            LocalDate day = DiaryDayMemory.get(setting.dayOf(LocalDateTime.now()));
            DiaryEntryDialog dialog = new DiaryEntryDialog(day, null, null, setting.isPortionsFirst(), onChanged);
            dialog.withGrams(Math.round(net * 10) / 10.0);
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** What is left of the stored recipe: in the piece picked (none: no container), weighed now. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "batch", type = Batch.class),
                    @APILocals(name = "moved", type = Batch.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void setLeft() {
        Batch batch = stored.getValue();
        if (batch == null || scale.getValue() == null) {
            stored.setInvalid(batch == null);
            return;
        }
        try {
            Batch moved = batchService.change(batch, piece.getValue(), null, null, batch.getKeepForDays());
            batchService.weigh(moved, scale.getValue(), lid.getValue(), null);
            onChanged.run();
            close();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: weighs as the fields would. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "chosen", type = Cookware.class),
                    @APIParameter(name = "grams", type = double.class),
                    @APIParameter(name = "withLid", type = boolean.class)})
    public void weighForTest(Cookware chosen, double grams, boolean withLid) {
        piece.setValue(chosen);
        scale.setValue(grams);
        lid.setValue(withLid);
    }

    /** For tests: the result line. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String resultForTest() {
        return result.getText();
    }

    /** For tests: sets what is left of the stored recipe. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "batch", type = Batch.class)})
    public void setLeftForTest(Batch batch) {
        stored.setValue(batch);
        setLeft();
    }
}
