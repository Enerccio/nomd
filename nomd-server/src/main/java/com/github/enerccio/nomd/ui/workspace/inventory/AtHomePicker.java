package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.ShopTexts;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Picks what is at home for a food a recipe names: any lot, also one that is only a name, or past its day. */
@Configurable(preConstruction = true)
class AtHomePicker extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private StockService stockService;

    private final Consumer<Lot> onPicked;
    private final TextField words = new TextField();
    private final Div rows = new Div();
    private List<Lot> lots = List.of();

    AtHomePicker(Food named, Consumer<Lot> onPicked) {
        this.onPicked = onPicked;
        setHeaderTitle(loc.getValue(NM_L.MSG_PICK_AT_HOME)
                .formatted(named.displayName(loc.getCurrentLanguage().code())));
        setWidth("34em");
        words.setPlaceholder(loc.getValue(NM_L.LABEL_SEARCH_DIARY_GO));
        words.setAriaLabel(loc.getValue(NM_L.LABEL_SEARCH_DIARY_GO));
        words.setClearButtonVisible(true);
        words.setWidthFull();
        words.setValueChangeMode(ValueChangeMode.LAZY);
        words.addValueChangeListener(e -> show());
        rows.addClassName(NomdCssStyles.STOCK_ROWS);
        add(words, rows);
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()));
        try {
            lots = stockService.stock();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        show();
    }

    private void show() {
        rows.removeAll();
        for (Lot lot : shown()) {
            Button name = new Button(StockTexts.name(loc, lot.item()), e -> pick(lot));
            name.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            Span about = new Span(about(lot));
            about.addClassName(NomdCssStyles.SUGGEST_TOTAL);
            Div row = new Div(name, about);
            row.addClassName(NomdCssStyles.STOCK_ROW);
            rows.add(row);
        }
        if (rows.getComponentCount() == 0) {
            rows.add(new Span(loc.getValue(NM_L.MSG_NOTHING_TO_EAT)));
        }
    }

    private String about(Lot lot) {
        List<String> parts = new ArrayList<>();
        parts.add(StockTexts.amount(loc, lot));
        parts.add(StockTexts.place(loc, lot.item().getPlace()));
        if (lot.item().getUntil() != null) {
            parts.add(StockTexts.until(loc, lot.item()));
        }
        if (lot.item().getFood() == null) {
            parts.add(loc.getValue(NM_L.MSG_NAME_BECOMES_FOOD));
        }
        return String.join(" · ", parts);
    }

    private List<Lot> shown() {
        String text = ShopTexts.text(words.getValue());
        return lots.stream().filter(lot -> text.isBlank() || ShopTexts.text(StockTexts.name(loc, lot.item())).contains(text))
                .toList();
    }

    private void pick(Lot lot) {
        close();
        onPicked.accept(lot);
    }

    /** For tests: the names listed for the words. */
    List<String> namesForTest(String text) {
        words.setValue(text);
        return shown().stream().map(lot -> StockTexts.name(loc, lot.item())).toList();
    }

    /** For tests: picks the first one listed for the words. */
    void pickForTest(String text) {
        words.setValue(text);
        pick(shown().getFirst());
    }
}
