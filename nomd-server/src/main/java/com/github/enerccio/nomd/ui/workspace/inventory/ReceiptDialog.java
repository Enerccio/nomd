package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.ReceiptLineKind;
import com.github.enerccio.nomd.domain.collections.ReceiptMatch;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.service.ReceiptReadingService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.ReceiptService.Head;
import com.github.enerccio.nomd.domain.service.ReceiptService.LineChange;
import com.github.enerccio.nomd.domain.service.ReceiptService.Plan;
import com.github.enerccio.nomd.domain.service.ReceiptService.Planned;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.DataChangesOnPage;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.server.streams.InputStreamDownloadCallback;
import com.vaadin.flow.server.streams.InputStreamDownloadHandler;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One receipt: while it is read how far it is, then what was read, to be corrected and confirmed. What is new or differs from
 * what was scanned is shown first; what agrees and what is left out is folded. A confirmed one only shows what it was.
 */
@Configurable(preConstruction = true)
public class ReceiptDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private ReceiptReadingService readingService;

    @Autowired
    private ResourceService resourceService;

    private final Runnable onChanged;
    private final Div notes = new Div();
    private final Div head = new Div();
    private final Div content = new Div();
    private final Button confirm = new Button();
    private final Button again = new Button();
    private Receipt receipt;
    private Plan plan;
    private boolean sameOpen;
    private boolean outOpen;
    /** What is shown, so that a change elsewhere does not take the field out of the user's hands. */
    private ReceiptStatus shown;
    private Registration dataChanges;

    public ReceiptDialog(Receipt receipt, Runnable onChanged) {
        this.receipt = receipt;
        this.onChanged = onChanged;
        addClassName(NomdCssStyles.DIARY_DIALOG);
        for (Div part : List.of(notes, head, content)) {
            part.addClassName(NomdCssStyles.DIARY_DIALOG_FIELDS);
        }
        add(notes, head, content);
        Button delete = new Button(loc.getValue(L.LABEL_DELETE), e -> ConfirmDialog.show(
                loc.getValue(NM_L.MSG_DELETE_RECEIPT), this::delete));
        delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        again.setText(loc.getValue(NM_L.LABEL_READ_AGAIN));
        again.addClickListener(e -> {
            if (this.receipt.getStatus() == ReceiptStatus.DRAFT) {
                ConfirmDialog.show(loc.getValue(NM_L.MSG_READ_RECEIPT_AGAIN), this::readAgain);
            } else {
                readAgain();
            }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        confirm.addClickListener(e -> confirm());
        getFooter().add(delete, new Button(loc.getValue(L.LABEL_CLOSE), e -> close()), again, confirm);
        setWidth("48em");
        addAttachListener(e -> {
            stopListening();
            dataChanges = DataChangesOnPage.listen(e.getUI(), currentUser.getId(), this::reload);
        });
        addDetachListener(e -> stopListening());
        show();
    }

    private void stopListening() {
        if (dataChanges != null) {
            dataChanges.remove();
            dataChanges = null;
        }
    }

    /** Read in the meantime, or confirmed on the phone. */
    private void reload() {
        try {
            Receipt now = receiptService.latest(Integer.MAX_VALUE).stream()
                    .filter(one -> one.getId().equals(receipt.getId())).findFirst().orElse(null);
            if (now == null) {
                close();
            } else if (now.getStatus() != shown) {
                receipt = now;
                show();
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private interface Action {
        Receipt run() throws Exception;
    }

    private boolean run(Action action) {
        return run(action, false);
    }

    private boolean run(Action action, boolean typing) {
        boolean done = false;
        try {
            receipt = action.run();
            done = true;
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        show(typing);
        onChanged.run();
        return done;
    }

    private void delete() {
        try {
            receiptService.delete(receipt, false);
            close();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        onChanged.run();
    }

    private void readAgain() {
        run(() -> readingService.read(receipt));
    }

    private void confirm() {
        boolean repeated = plan != null && plan.repeats() != null;
        if (run(() -> receiptService.confirm(receipt, repeated))) {
            close();
        }
    }

    // --- what is shown ---

    private void show() {
        show(false);
    }

    /** @param typing the user is in the fields of the head: they stay as they are */
    private void show(boolean typing) {
        try {
            shown = receipt.getStatus();
            notes.removeAll();
            content.removeAll();
            if (!typing) {
                head.removeAll();
            }
            setHeaderTitle(StockTexts.receipt(loc, receipt));
            List<Resource> files = receiptService.files(receipt);
            boolean draft = shown == ReceiptStatus.DRAFT;
            again.setVisible((draft || shown == ReceiptStatus.FAILED) && !files.isEmpty());
            confirm.setVisible(draft);
            if (shown.isReading()) {
                ProgressBar progress = new ProgressBar();
                progress.setIndeterminate(true);
                content.add(hint(loc.getValue(NM_L.MSG_RECEIPT_READING)), progress);
            } else if (shown == ReceiptStatus.FAILED) {
                content.add(warning(loc.getValue(NM_L.ERROR_RECEIPT_NOT_READ)));
                if (receipt.getReadingError() != null) {
                    content.add(hint(receipt.getReadingError()));
                }
            } else {
                plan = receiptService.plan(receipt);
                confirm.setText(loc.getValue(plan.repeats() == null ? NM_L.LABEL_ADD_TO_INVENTORY : NM_L.LABEL_ADD_AGAIN));
                notes();
                if (draft && !typing) {
                    head.add(head());
                }
                lines(draft);
            }
            if (!files.isEmpty()) {
                content.add(files(files));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Div hint(String text) {
        Div hint = new Div(text);
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        return hint;
    }

    private Div warning(String text) {
        Div warning = new Div(text);
        warning.addClassName(NomdCssStyles.RECEIPT_WARNING);
        return warning;
    }

    private String money(double value) {
        return StockTexts.money(loc, value, receipt.getCurrency());
    }

    /** What the user should know before confirming. */
    private void notes() {
        if (plan.repeats() != null) {
            notes.add(warning(loc.getValue(NM_L.MSG_RECEIPT_REPEATS).formatted(StockTexts.receipt(loc, plan.repeats()))));
        }
        if (plan.difference() != null) {
            notes.add(warning(loc.getValue(NM_L.MSG_RECEIPT_DIFFERENCE).formatted(
                    money(receipt.getTotal() + plan.difference()), money(receipt.getTotal()))));
        }
        if (receipt.isDone()) {
            return;
        }
        if (plan.trip() != null) {
            notes.add(hint(loc.getValue(NM_L.MSG_RECEIPT_COMPLETES).formatted(plan.trip().getShop() != null
                    ? plan.trip().getShop() : StockTexts.day(loc, plan.trip().getDay()))));
        }
        if (receipt.getWords() != null && !receipt.getWords().isBlank()) {
            notes.add(hint(receipt.getWords()));
        }
    }

    private Div head() {
        TextField shop = new TextField(loc.getValue(NM_L.LABEL_SHOP));
        shop.setValue(Objects.requireNonNullElse(receipt.getShop(), ""));
        DatePicker day = new DatePicker(loc.getValue(NM_L.ENUM_PRODUCT_PHOTO_DATE));
        day.setLocale(loc.getLocale());
        day.setValue(receipt.getDay());
        TimePicker time = new TimePicker(loc.getValue(NM_L.LABEL_TIME));
        time.setLocale(loc.getLocale());
        time.setValue(receipt.getTime());
        FormulaField total = new FormulaField(loc.getValue(NM_L.LABEL_TOTAL));
        total.setValue(receipt.getTotal());
        TextField currency = new TextField(loc.getValue(NM_L.LABEL_CURRENCY));
        currency.setValue(Objects.requireNonNullElse(receipt.getCurrency(), ""));
        currency.setMaxLength(3);
        Runnable save = () -> run(() -> receiptService.change(receipt, new Head(shop.getValue(), day.getValue(),
                time.getValue(), total.getValue(), receipt.getDiscount(), currency.getValue())), true);
        shop.addValueChangeListener(e -> save.run());
        day.addValueChangeListener(e -> save.run());
        time.addValueChangeListener(e -> save.run());
        total.addValueChangeListener(e -> save.run());
        currency.addValueChangeListener(e -> save.run());
        Div fields = new Div(shop, day, time, total, currency);
        fields.addClassName(NomdCssStyles.RECEIPT_HEAD);
        return fields;
    }

    private void lines(boolean draft) {
        List<Planned> first = new ArrayList<>();
        List<Planned> same = new ArrayList<>();
        List<Planned> out = new ArrayList<>();
        for (Planned line : plan.lines()) {
            // what could not be read is not hidden: it may be food
            boolean unread = line.line().kind() == ReceiptLineKind.UNREADABLE;
            (line.line().out() && !unread ? out : draft && line.effect().isSame() ? same : first).add(line);
        }
        Div rows = new Div();
        rows.addClassNames(NomdCssStyles.STOCK_ROWS, NomdCssStyles.RECEIPT_LINES);
        first.forEach(line -> rows.add(row(line, draft)));
        content.add(rows);
        if (!same.isEmpty()) {
            Details details = folded(NM_L.LABEL_AS_SCANNED, same, draft);
            details.setOpened(sameOpen || first.isEmpty());
            details.addOpenedChangeListener(e -> sameOpen = e.isOpened());
            content.add(details);
        }
        if (!out.isEmpty()) {
            Details details = folded(NM_L.ENUM_RECEIPT_EFFECT_NOTHING, out, draft);
            details.setOpened(outOpen);
            details.addOpenedChangeListener(e -> outOpen = e.isOpened());
            content.add(details);
        }
        if (draft && !plan.notPaid().isEmpty()) {
            Div missing = new Div();
            for (ReceiptService.Scanned one : plan.notPaid()) {
                missing.add(new Div(one.label() + " · " + StockTexts.amount(loc, one.lots().getFirst().item(), one.amount())));
            }
            content.add(new Details(loc.getValue(NM_L.LABEL_NOT_ON_RECEIPT) + " (" + plan.notPaid().size() + ")", missing));
        }
    }

    private Details folded(NM_L title, List<Planned> lines, boolean draft) {
        Div rows = new Div();
        rows.addClassNames(NomdCssStyles.STOCK_ROWS, NomdCssStyles.RECEIPT_LINES);
        lines.forEach(line -> rows.add(row(line, draft)));
        return new Details(loc.getValue(title) + " (" + lines.size() + ")", rows);
    }

    private Div row(Planned planned, boolean draft) {
        ReceiptLine line = planned.line();
        String called = planned.food() != null ? planned.food().displayName(loc.getCurrentLanguage().code())
                : line.label() == null ? loc.getValue(NM_L.ENUM_RECEIPT_LINE_UNREADABLE) : line.label();
        Div about = new Div();
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (draft) {
            Checkbox in = new Checkbox(!line.out());
            in.setAriaLabel(called);
            in.addValueChangeListener(e -> run(() -> receiptService.changeLine(receipt, line.number(),
                    new LineChange(null, null, null, null, null, null, !e.getValue()))));
            Button name = new Button(called, e -> new ReceiptLineDialog(planned, receipt.getCurrency(),
                    change -> run(() -> receiptService.changeLine(receipt, line.number(), change))).open());
            name.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            about.add(in, name);
        } else {
            about.add(new Span(called));
        }
        if (line.kind() == ReceiptLineKind.FOOD) {
            Span amount = new Span(StockTexts.amount(loc, planned.food(), line.unit(), line.amount(), line.size()));
            amount.addClassName(NomdCssStyles.STOCK_LEFT);
            about.add(amount);
        } else {
            about.add(tag(loc.getValue(line.kind().getLabel()), line.kind() == ReceiptLineKind.UNREADABLE
                    ? NomdCssStyles.STOCK_TAG_SOON : null));
        }
        if (draft && !line.out()) {
            if (line.match() != null) {
                about.add(tag(loc.getValue(line.match().getLabel()), line.match() == ReceiptMatch.PROPOSED
                        ? NomdCssStyles.STOCK_TAG_SOON : null));
            }
            about.add(tag(loc.getValue(planned.effect().getLabel()), NomdCssStyles.STOCK_TAG_COLD));
        }
        if (line.text() != null && !line.text().equals(called)) {
            Span text = new Span(line.text());
            text.addClassName(NomdCssStyles.RECEIPT_TEXT);
            about.add(text);
        }
        Div row = new Div(about);
        if (line.price() != null) {
            Span price = new Span(money(line.price()));
            price.addClassName(NomdCssStyles.STOCK_LEFT);
            row.add(price);
        }
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private static Span tag(String text, String style) {
        Span tag = new Span(text);
        tag.addClassName(NomdCssStyles.STOCK_TAG);
        if (style != null) {
            tag.addClassName(style);
        }
        return tag;
    }

    private Div files(List<Resource> files) {
        Div links = new Div();
        links.addClassName(NomdCssStyles.RECEIPT_FILES);
        for (Resource resource : files) {
            String name = resource.getOriginalName() == null || resource.getOriginalName().isBlank() ? resource.getUuid()
                    : resource.getOriginalName();
            Anchor link = new Anchor(new InputStreamDownloadHandler((InputStreamDownloadCallback) event -> {
                byte[] data;
                try {
                    data = resourceService.getResourceData(resource);
                } catch (IOException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IOException(e);
                }
                return new DownloadResponse(new ByteArrayInputStream(data), name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_"),
                        resource.getMimeType() == null ? "application/octet-stream" : resource.getMimeType(), data.length);
            }).inline(), name);
            link.setTarget(AnchorTarget.BLANK);
            links.add(link);
        }
        if (!shown.isReading()) {
            Button remove = new Button(loc.getValue(NM_L.LABEL_REMOVE_PHOTOS), e -> ConfirmDialog.show(
                    loc.getValue(NM_L.MSG_REMOVE_RECEIPT_PHOTOS), () -> run(() -> receiptService.removeFiles(receipt))));
            remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            links.add(remove);
        }
        return links;
    }

    String textForTest() {
        return notes.getElement().getTextRecursively() + content.getElement().getTextRecursively();
    }

    void confirmForTest() {
        confirm();
    }
}
