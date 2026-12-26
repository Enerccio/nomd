package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.service.ReceiptReadingService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.DataChangesOnPage;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The receipts: a new one from its photos or PDF, which the server reads on its own, the ones there are with how far they
 * are, the foods remembered for the shops' texts, and those that stand for a food recipes name.
 */
@Configurable(preConstruction = true)
public class ReceiptsDialog extends Dialog {

    private static final int LATEST = 100;

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private ReceiptReadingService readingService;

    @Autowired
    private StockLinkService linkService;

    private final Runnable onChanged;
    private final List<ReceiptService.NewFile> files = new ArrayList<>();
    private final Upload upload = new Upload();
    private final Div picked = new Div();
    private final Button read = new Button();
    private final Div receipts = new Div();
    private final Div texts = new Div();
    private final Div standIns = new Div();
    private Registration dataChanges;

    public ReceiptsDialog(Runnable onChanged) {
        this.onChanged = onChanged;
        setHeaderTitle(loc.getValue(NM_L.LABEL_RECEIPTS));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        receipts.addClassName(NomdCssStyles.STOCK_ROWS);
        texts.addClassName(NomdCssStyles.STOCK_ROWS);
        standIns.addClassName(NomdCssStyles.STOCK_ROWS);
        TabSheet tabs = new TabSheet();
        tabs.addClassName(NomdCssStyles.RECEIPT_TABS);
        tabs.add(loc.getValue(NM_L.LABEL_RECEIPTS), new Div(adding(), receipts));
        tabs.add(loc.getValue(NM_L.LABEL_RECEIPT_TEXTS), new Div(hint(NM_L.MSG_RECEIPT_TEXTS_HINT), texts));
        tabs.add(loc.getValue(NM_L.LABEL_STAND_INS), new Div(hint(NM_L.MSG_STAND_INS_HINT), standIns));
        add(tabs);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        setWidth("44em");
        addAttachListener(e -> {
            stopListening();
            dataChanges = DataChangesOnPage.listen(e.getUI(), currentUser.getId(), this::show);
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

    private Div hint(NM_L text) {
        Div hint = new Div(loc.getValue(text));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        return hint;
    }

    // --- a new one ---

    private Div adding() {
        upload.setUploadHandler(new InMemoryUploadHandler((metadata, data) -> addFile(metadata.fileName(), data)));
        upload.setAcceptedFileExtensions(".pdf", ".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS_OR_PDF), VaadinIcon.UPLOAD.create()));
        upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        // the parts of a long receipt arrive in the order they were picked in
        upload.getElement().setProperty("maxConcurrentUploads", 1);
        JavascriptLibrary.forwardPastedImages(getElement(), upload.getElement());
        picked.addClassName(NomdCssStyles.STOCK_ROWS);
        read.setText(loc.getValue(NM_L.LABEL_READ_RECEIPT));
        read.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        read.addClickListener(e -> read());
        read.setVisible(false);
        Div adding = new Div(hint(NM_L.MSG_RECEIPT_HINT), upload, picked, read);
        adding.addClassName(NomdCssStyles.RECEIPT_ADDING);
        return adding;
    }

    private void addFile(String name, byte[] data) {
        if (files.size() >= ReceiptService.MAX_FILES) {
            return;
        }
        if (Documents.isPdf(data)) {
            files.add(new ReceiptService.NewFile(name, data));
        } else {
            try {
                files.add(new ReceiptService.NewFile(name, PhotoLogDialog.scaledReceipt(data)));
            } catch (IOException e) {
                Notification.warning(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
            }
        }
        showPicked();
    }

    private void showPicked() {
        picked.removeAll();
        for (int i = 0; i < files.size(); i++) {
            ReceiptService.NewFile file = files.get(i);
            Button remove = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> {
                files.remove(file);
                showPicked();
            });
            remove.addThemeVariants(ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_TERTIARY);
            remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
            remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
            int index = i;
            Button up = new Button(VaadinIcon.ARROW_UP.create(), e -> {
                files.remove(file);
                files.add(index - 1, file);
                showPicked();
            });
            up.addThemeVariants(ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_TERTIARY);
            up.setTooltipText(loc.getValue(L.LABEL_MOVE_UP));
            up.setAriaLabel(loc.getValue(L.LABEL_MOVE_UP));
            up.setVisible(index > 0);
            Div row = new Div(new Span((i + 1) + ". " + file.name()), up, remove);
            row.addClassName(NomdCssStyles.STOCK_ROW);
            picked.add(row);
        }
        read.setVisible(!files.isEmpty());
    }

    private void read() {
        run(() -> {
            readingService.add(List.copyOf(files), null);
            files.clear();
            upload.clearFileList();
            showPicked();
        });
    }

    // --- what there is ---

    private interface Action {
        void run() throws Exception;
    }

    private void run(Action action) {
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        show();
        onChanged.run();
    }

    private void show() {
        try {
            receipts.removeAll();
            List<Receipt> latest = receiptService.latest(LATEST);
            if (latest.isEmpty()) {
                receipts.add(hint(NM_L.MSG_RECEIPTS_EMPTY));
            }
            for (Receipt receipt : latest) {
                receipts.add(row(receipt));
            }
            texts.removeAll();
            List<StockLink> links = linkService.links();
            if (links.isEmpty()) {
                texts.add(hint(NM_L.MSG_RECEIPT_TEXTS_EMPTY));
            }
            for (StockLink link : links) {
                texts.add(row(link));
            }
            standIns.removeAll();
            for (StockLink link : linkService.standInLinks()) {
                standIns.add(standIn(link));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Div row(Receipt receipt) {
        Button name = new Button(StockTexts.receipt(loc, receipt), e -> new ReceiptDialog(receipt, () -> {
            show();
            onChanged.run();
        }).open());
        name.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        Div about = new Div(name);
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        if (receipt.getTotal() != null) {
            Span total = new Span(StockTexts.money(loc, receipt.getTotal(), receipt.getCurrency()));
            total.addClassName(NomdCssStyles.STOCK_LEFT);
            about.add(total);
        }
        if (!receipt.isDone()) {
            Span state = new Span(StockTexts.state(loc, receipt));
            state.addClassNames(NomdCssStyles.STOCK_TAG, receipt.getStatus().isReading() ? NomdCssStyles.STOCK_TAG_COLD
                    : NomdCssStyles.STOCK_TAG_SOON);
            about.add(state);
        }
        Div row = new Div(about);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private Div row(StockLink link) {
        Span text = new Span(link.getPrinted() == null ? link.getText() : link.getPrinted());
        text.addClassName(NomdCssStyles.RECEIPT_TEXT);
        Span food = new Span(link.getFood().displayName(loc.getCurrentLanguage().code()) + (link.getSize() == null ? ""
                : " · " + StockTexts.measure(loc, link.getFood(), link.getSize())));
        Span shop = new Span(link.getShopName() == null ? "" : link.getShopName());
        shop.addClassName(NomdCssStyles.DASHBOARD_HINT);
        return row(link, new Div(text, food, shop));
    }

    private Div standIn(StockLink link) {
        return row(link, new Div(new Span(loc.getValue(NM_L.MSG_STANDS_FOR).formatted(
                link.getFood().displayName(loc.getCurrentLanguage().code()),
                link.getPrinted() == null ? link.getText() : link.getPrinted()))));
    }

    /** What is remembered, with the button that forgets it. */
    private Div row(StockLink link, Div about) {
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        Button forget = new Button(loc.getValue(NM_L.LABEL_FORGET), e -> run(() -> linkService.forget(link.getUuid())));
        forget.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div row = new Div(about, forget);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    void addForTest(String name, byte[] data) {
        addFile(name, data);
        read();
    }

    String receiptsForTest() {
        return receipts.getElement().getTextRecursively();
    }

    String standInsForTest() {
        return standIns.getElement().getTextRecursively();
    }

    String textsForTest() {
        return texts.getElement().getTextRecursively();
    }
}
