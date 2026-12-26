package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import java.util.Collection;

/** What the inventory says in passing: that the last of a food was eaten, and that one ran out, with its undo. */
public final class StockNotices {

    private static final int DURATION = 6000;

    private StockNotices() {
    }

    /** Of entries just logged, says which took the last of their food; nothing when there was more, or none at home. */
    public static void last(Localization loc, StockService stock, Collection<DiaryEntry> logged) throws Exception {
        for (DiaryEntry entry : stock.tookLast(logged)) {
            Notification.show(loc.getValue(NM_L.MSG_LAST_ONE)
                    .formatted(entry.getFood().displayName(loc.getCurrentLanguage().code())), DURATION,
                    Notification.Position.BOTTOM_START);
        }
    }

    /** A recipe was cooked: that it is done, with its undo, and what it took the last of. */
    public static void cooked(Localization loc, CookingService cookings, CookingService.Cooked cooked, Runnable onChanged) {
        Notification notice = new Notification();
        notice.setDuration(DURATION);
        Button undo = new Button(loc.getValue(NM_L.LABEL_UNDO), e -> {
            notice.close();
            try {
                cookings.undo(cooked.cooking());
                onChanged.run();
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        undo.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div content = new Div(new Span(loc.getValue(NM_L.MSG_COOKING_DONE)), undo);
        content.addClassName(NomdCssStyles.STOCK_ABOUT);
        notice.add(content);
        notice.open();
        for (Food food : cooked.last()) {
            Notification.show(loc.getValue(NM_L.MSG_LAST_ONE).formatted(food.displayName(loc.getCurrentLanguage().code())),
                    DURATION, Notification.Position.BOTTOM_START);
        }
    }

    /** The user says that the food of the lot ran out; taken back with the button of the notice. */
    public static Lot ranOut(Localization loc, StockService stock, Lot lot, Runnable onChanged) throws Exception {
        Lot empty = stock.ranOut(lot.item());
        Notification notice = new Notification();
        notice.setDuration(DURATION);
        Button undo = new Button(loc.getValue(NM_L.LABEL_UNDO), e -> {
            notice.close();
            try {
                stock.undoRanOut(lot.item());
                onChanged.run();
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        undo.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div content = new Div(new Span(StockTexts.name(loc, lot.item()) + " · " + loc.getValue(NM_L.LABEL_RAN_OUT)), undo);
        content.addClassName(NomdCssStyles.STOCK_ABOUT);
        notice.add(content);
        notice.open();
        return empty;
    }
}
