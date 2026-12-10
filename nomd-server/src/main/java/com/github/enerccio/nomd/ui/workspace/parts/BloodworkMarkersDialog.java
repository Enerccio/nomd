package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.LabCategory;
import com.github.enerccio.nomd.domain.model.OwnLabMarker;
import com.github.enerccio.nomd.domain.service.LabReportService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;

/**
 * The user's own markers of blood tests: each with its name, unit and group, changed here; one no report uses can be
 * removed, and a new one added (a result naming a test nomd does not know adds one too).
 */
@Configurable(preConstruction = true)
@Extendable
public class BloodworkMarkersDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private LabReportService labReportService;

    private final Runnable onChanged;
    private final Div list = new Div();
    private final Span empty = new Span();
    private final List<Row> rows = new ArrayList<>();

    /** A marker in the dialog: its fields, and its code ({@code null} for one added here and not saved). */
    private record Row(String code, TextField name, TextField unit, Select<LabCategory> category, Div line) {
    }

    public BloodworkMarkersDialog(Runnable onChanged) {
        this.onChanged = onChanged;
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "add", type = Button.class),
                    @APILocals(name = "marker", type = OwnLabMarker.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "close", type = Button.class)})
    private void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_OWN_MARKERS));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        Span hint = new Span(loc.getValue(NM_L.MSG_OWN_MARKERS_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        empty.setText(loc.getValue(NM_L.MSG_NO_OWN_MARKERS));
        empty.addClassName(NomdCssStyles.DASHBOARD_HINT);
        list.addClassName(NomdCssStyles.BLOODWORK_MARKERS);
        Button add = new Button(loc.getValue(NM_L.LABEL_ADD_MARKER), VaadinIcon.PLUS.create(),
                e -> addRow(new OwnLabMarker(null, "", null, null)));
        add.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        add(hint, list, empty, add);
        try {
            for (OwnLabMarker marker : labReportService.ownMarkers()) {
                addRow(marker);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        showEmpty();
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button close = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(close, save);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "marker", type = OwnLabMarker.class)},
            locals = {@APILocals(name = "name", type = TextField.class),
                    @APILocals(name = "unit", type = TextField.class),
                    @APILocals(name = "category", type = Select.class),
                    @APILocals(name = "line", type = Div.class),
                    @APILocals(name = "row", type = Row.class),
                    @APILocals(name = "remove", type = Button.class)})
    private void addRow(OwnLabMarker marker) {
        TextField name = new TextField(loc.getValue(L.LABEL_NAME));
        name.setValue(marker.name() == null ? "" : marker.name());
        TextField unit = new TextField(loc.getValue(NM_L.LABEL_UNIT_NAME));
        unit.setValue(marker.unit() == null ? "" : marker.unit());
        unit.addClassName(NomdCssStyles.BLOODWORK_NUMBER);
        Select<LabCategory> category = new Select<>();
        category.setLabel(loc.getValue(NM_L.LABEL_CATEGORY));
        category.setItems(LabCategory.values());
        category.setItemLabelGenerator(c -> loc.getValue(c.getLabel()));
        category.setValue(marker.categoryOrOther());
        Div line = new Div();
        line.addClassName(NomdCssStyles.SUPPLEMENTS_FIELDS);
        Row row = new Row(marker.code(), name, unit, category, line);
        Button remove = new Button(VaadinIcon.TRASH.create(), e -> remove(row));
        remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        line.add(name, unit, category, remove);
        rows.add(row);
        list.add(line);
        showEmpty();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void showEmpty() {
        empty.setVisible(rows.isEmpty());
    }

    /** Removes the marker at once (it is not in any report), or tells that a report uses it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = BloodworkMarkersDialog.Row.class)},
            locals = {@APILocals(name = "e", type = IllegalStateException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void remove(Row row) {
        try {
            if (row.code() != null) {
                labReportService.removeMarker(row.code());
                onChanged.run();
            }
            rows.remove(row);
            list.remove(row.line());
            showEmpty();
        } catch (IllegalStateException e) {
            Notification.show(loc.getValue(NM_L.ERROR_MARKER_IN_USE).formatted(row.name().getValue()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "row", type = BloodworkMarkersDialog.Row.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        for (Row row : rows) {
            if (row.name().getValue().isBlank()) {
                row.name().setInvalid(true);
                Notification.show(loc.getValue(NM_L.ERROR_MARKER_NAME_EMPTY));
                return;
            }
        }
        try {
            for (Row row : rows) {
                if (row.code() == null) {
                    labReportService.addMarker(row.name().getValue(), row.unit().getValue(), row.category().getValue());
                } else {
                    labReportService.changeMarker(new OwnLabMarker(row.code(), row.name().getValue(),
                            row.unit().getValue(), row.category().getValue()));
                }
            }
            close();
            onChanged.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
