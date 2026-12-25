package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService.DateRead;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Photos of packages whose dates the language model reads; what it read goes to {@code onRead}, nothing is set. */
@Configurable(preConstruction = true)
public class StockDatesDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(StockDatesDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    private final List<Lot> lots;
    private final Consumer<List<DateRead>> onRead;
    private final Map<String, byte[]> photos = new LinkedHashMap<>();
    private final Div picked = new Div();
    private final Div status = new Div();
    private final Button read = new Button();
    private volatile boolean cancelled;

    public StockDatesDialog(List<Lot> lots, Consumer<List<DateRead>> onRead) {
        this.lots = lots;
        this.onRead = onRead;
        setHeaderTitle(loc.getValue(NM_L.LABEL_READ_DATES));
        Upload upload = new Upload(new InMemoryUploadHandler((metadata, data) -> pick(metadata.fileName(), data)));
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS), VaadinIcon.CAMERA.create()));
        upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(getElement(), upload.getElement());
        status.addClassName(NomdCssStyles.DASHBOARD_HINT);
        add(upload, picked, status);
        read.setText(loc.getValue(NM_L.LABEL_READ_PHOTOS));
        read.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        read.setEnabled(false);
        read.addClickListener(e -> start());
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), read);
        addDetachListener(e -> cancelled = true);
        setWidth("30em");
    }

    private void pick(String name, byte[] data) {
        try {
            String key = name;
            for (int i = 2; photos.containsKey(key); i++) {
                key = i + "-" + name;
            }
            photos.put(key, PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE));
        } catch (IOException e) {
            Notification.show(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
        }
        picked.setText(String.join(", ", photos.keySet()));
        read.setEnabled(!photos.isEmpty());
    }

    private void start() {
        try {
            AI ai = assistantService.model(AssistantTask.FOOD_LABELS);
            if (ai == null || !ai.isMultimodal()) {
                Notification.show(ai == null ? loc.getValue(NM_L.ERROR_NO_MODEL)
                        : loc.getValue(NM_L.ERROR_MODEL_NOT_MULTIMODAL).formatted(ai.getName()));
                return;
            }
            read.setEnabled(false);
            status.setText(loc.getValue(NM_L.MSG_PHOTOS_ARE_READ));
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            List<byte[]> pictures = new ArrayList<>(photos.values());
            Thread.ofVirtual().name("stock-dates").start(() -> read(ai, pictures, ui, request));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void read(AI ai, List<byte[]> pictures, UI ui, RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            DiaryAssistantService.DatesAnswer answer = assistantService.readDates(ai, lots, pictures,
                    (name, arguments) -> { }, () -> cancelled || ui.isClosing());
            KeepingDialog.onPage(ui, () -> {
                if (answer.dates().isEmpty()) {
                    status.setText(loc.getValue(NM_L.MSG_NO_DATES_READ)
                            + (answer.text() == null ? "" : " " + answer.text()));
                    read.setEnabled(true);
                } else {
                    close();
                    onRead.accept(answer.dates());
                }
            });
        } catch (Exception e) {
            log.warn("Reading the dates of packages failed", e);
            String error = InferenceErrors.messageOf(loc, e);
            KeepingDialog.onPage(ui, () -> {
                status.setText(error);
                read.setEnabled(true);
            });
        }
    }
}
