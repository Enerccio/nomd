package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The places food is kept at: added, renamed, put into order, removed. Each change is saved at once. */
@Configurable(preConstruction = true)
public class StockPlacesDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private StockPlaceService placeService;

    private final Runnable onChanged;
    private final Div rows = new Div();

    public StockPlacesDialog(Runnable onChanged) {
        this.onChanged = onChanged;
        setHeaderTitle(loc.getValue(NM_L.LABEL_PLACES));
        rows.addClassName(NomdCssStyles.STOCK_ROWS);
        TextField name = new TextField();
        name.setPlaceholder(loc.getValue(NM_L.LABEL_NEW_PLACE));
        name.setAriaLabel(loc.getValue(NM_L.LABEL_NEW_PLACE));
        Select<StoragePlace> kind = kind(StoragePlace.ROOM);
        Button add = new Button(loc.getValue(NM_L.LABEL_NEW_PLACE), VaadinIcon.PLUS.create(), e -> {
            if (name.isEmpty() || name.getValue().isBlank()) {
                name.focus();
                return;
            }
            run(() -> placeService.add(name.getValue().strip(), kind.getValue()));
            name.clear();
        });
        Div create = new Div(name, kind, add);
        create.addClassName(NomdCssStyles.STOCK_ROW);
        add(rows, create);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        setWidth("36em");
        show();
    }

    private Select<StoragePlace> kind(StoragePlace value) {
        Select<StoragePlace> kind = new Select<>();
        kind.setItems(StoragePlace.values());
        kind.setItemLabelGenerator(one -> loc.getValue(one.getLabel()));
        kind.setValue(value);
        kind.setAriaLabel(loc.getValue(NM_L.LABEL_STORAGE_PLACE));
        return kind;
    }

    private interface Action {
        void run() throws Exception;
    }

    private void run(Action action) {
        try {
            action.run();
            show();
            onChanged.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void show() {
        rows.removeAll();
        try {
            List<StockPlace> places = placeService.places().stream().filter(place -> !place.isWaiting()).toList();
            for (int i = 0; i < places.size(); i++) {
                rows.add(row(places, i));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Div row(List<StockPlace> places, int index) {
        StockPlace place = places.get(index);
        TextField name = new TextField();
        name.setValue(place.getName());
        name.setAriaLabel(loc.getValue(L.LABEL_NAME));
        Select<StoragePlace> kind = kind(place.getKind());
        name.addValueChangeListener(e -> {
            if (e.isFromClient() && !e.getValue().isBlank()) {
                run(() -> placeService.change(place, e.getValue().strip(), kind.getValue()));
            }
        });
        kind.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                run(() -> placeService.change(place, place.getName(), e.getValue()));
            }
        });
        Button up = icon(VaadinIcon.ARROW_UP, L.LABEL_MOVE_UP, () -> move(places, index, -1));
        up.setEnabled(index > 0);
        Button down = icon(VaadinIcon.ARROW_DOWN, L.LABEL_MOVE_DOWN, () -> move(places, index, 1));
        down.setEnabled(index < places.size() - 1);
        Button remove = icon(VaadinIcon.TRASH, L.LABEL_REMOVE, () -> ConfirmDialog.show(
                loc.getValue(NM_L.MSG_REMOVE_PLACE).formatted(place.getName()), () -> run(() -> placeService.remove(place))));
        Div row = new Div(name, kind, up, down, remove);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private Button icon(VaadinIcon icon, L label, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_TERTIARY);
        button.setTooltipText(loc.getValue(label));
        button.setAriaLabel(loc.getValue(label));
        return button;
    }

    private void move(List<StockPlace> places, int index, int by) {
        List<StockPlace> order = new ArrayList<>(places);
        Collections.swap(order, index, index + by);
        run(() -> placeService.arrange(order));
    }
}
