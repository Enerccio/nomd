package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A food's barcodes: a small field to type them in (when editable; several are separated by spaces) and each drawn
 * under it.
 */
@Configurable
@Extendable
public class BarcodeView extends Div {

    @Autowired
    private Localization loc;

    private final boolean editable;
    private final TextField field = new TextField();
    private final Div codes = new Div();
    private Runnable onChange = () -> { };

    public BarcodeView(boolean editable) {
        this.editable = editable;
        addClassName(NomdCssStyles.BARCODE_VIEW);
        codes.addClassName(NomdCssStyles.BARCODE_VIEW_CODES);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = BarcodeView.class))
    public BarcodeView create() {
        if (editable) {
            field.setLabel(loc.getValue(NM_L.LABEL_BARCODE));
            field.setAllowedCharPattern("[0-9 ]");
            field.setValueChangeMode(ValueChangeMode.LAZY);
            field.addClassName(NomdCssStyles.BARCODE_VIEW_FIELD);
            field.addValueChangeListener(e -> {
                draw();
                if (e.isFromClient()) {
                    onChange.run();
                }
            });
            add(field);
        }
        add(codes);
        return this;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "barcodes", type = List.class)})
    public void setBarcodes(List<String> barcodes) {
        field.setValue(String.join(" ", barcodes));
        draw();
    }

    /** The codes as typed, digits only. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            locals = {@APILocals(name = "list", type = List.class),
                    @APILocals(name = "part", type = String.class),
                    @APILocals(name = "code", type = String.class)})
    public List<String> getBarcodes() {
        List<String> list = new ArrayList<>();
        for (String part : Arrays.asList(field.getValue().trim().split("\\s+"))) {
            String code = Food.normalizeBarcode(part);
            if (code != null && !list.contains(code)) {
                list.add(code);
            }
        }
        return list;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "list", type = List.class),
                    @APILocals(name = "none", type = Span.class),
                    @APILocals(name = "code", type = String.class),
                    @APILocals(name = "svg", type = String.class),
                    @APILocals(name = "drawn", type = Html.class),
                    @APILocals(name = "text", type = Span.class)})
    private void draw() {
        codes.removeAll();
        List<String> list = getBarcodes();
        if (list.isEmpty() && !editable) {
            Span none = new Span(loc.getValue(NM_L.MSG_NO_BARCODE));
            none.addClassName(NomdCssStyles.BARCODE_VIEW_NONE);
            codes.add(none);
        }
        for (String code : list) {
            String svg = Ean.svg(code);
            if (svg != null) {
                Html drawn = new Html(svg);
                codes.add(drawn);
            } else {
                Span text = new Span(code);
                text.addClassName(NomdCssStyles.BARCODE_VIEW_TEXT);
                codes.add(text);
            }
        }
    }
}
