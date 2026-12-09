package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reading a piece of cookware from photos: photos of the empty piece (on the kitchen scale, best) and its weights in
 * words when the scale does not show them; the language model saves the piece with the weights it reads, the first
 * photo kept as the piece's. The dialog closes with the pieces saved, or says why none was.
 */
@Configurable(preConstruction = true)
@Extendable
public class KitchenwarePhotoDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(KitchenwarePhotoDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    private final Consumer<List<Cookware>> onSaved;
    private final Map<String, byte[]> photos = new LinkedHashMap<>();
    private final Upload upload = new Upload();
    private final Div picked = new Div();
    private final TextArea description = new TextArea();
    private final Div status = new Div();
    private final Button read = new Button();
    private volatile boolean working;
    private volatile boolean cancelled;

    public KitchenwarePhotoDialog(Consumer<List<Cookware>> onSaved) {
        this.onSaved = onSaved;
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "hint", type = Div.class),
                    @APILocals(name = "handler", type = InMemoryUploadHandler.class),
                    @APILocals(name = "close", type = Button.class)})
    private void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_PIECE_FROM_PHOTOS));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        Div hint = new Div(loc.getValue(NM_L.MSG_KITCHENWARE_PHOTOS_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        InMemoryUploadHandler handler = new InMemoryUploadHandler((metadata, data) -> addPhoto(metadata.fileName(),
                data));
        upload.setUploadHandler(handler);
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS), VaadinIcon.CAMERA.create()));
        upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(getElement(), upload.getElement());
        description.setLabel(loc.getValue(L.LABEL_DESCRIPTION));
        description.setWidthFull();
        status.addClassName(NomdCssStyles.DASHBOARD_HINT);
        status.setVisible(false);
        add(hint, upload, picked, description, status);
        read.setText(loc.getValue(NM_L.LABEL_READ_PHOTOS));
        read.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        read.addClickListener(e -> start());
        read.setEnabled(false);
        Button close = new Button(loc.getValue(L.LABEL_CANCEL), e -> {
            cancelled = true;
            close();
        });
        getFooter().add(close, read);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(read);
        addDialogCloseActionListener(e -> {
            cancelled = true;
            close();
        });
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "data", type = byte[].class)},
            locals = {@APILocals(name = "e", type = IOException.class)})
    private void addPhoto(String name, byte[] data) {
        try {
            photos.put(name, PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE));
        } catch (IOException e) {
            Notification.show(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
            return;
        }
        picked.setText(String.join(", ", photos.keySet()));
        read.setEnabled(!working);
    }

    /** The model to ask, {@code null} (and the user told why) when there is none or it does not take photos. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = AI.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "e", type = Exception.class)})
    private AI usableModel() {
        try {
            AI ai = assistantService.model();
            if (ai == null) {
                Notification.show(loc.getValue(NM_L.ERROR_NO_MODEL));
                return null;
            }
            if (!ai.isMultimodal()) {
                Notification.show(loc.getValue(NM_L.ERROR_MODEL_NOT_MULTIMODAL).formatted(ai.getName()));
                return null;
            }
            return ai;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** Sends the photos and the description; the model answers on a thread of its own, in the page's request scope. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "text", type = String.class),
                    @APILocals(name = "message", type = LLMChatMessage.class),
                    @APILocals(name = "kept", type = Map.Entry.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class)})
    private void start() {
        if (photos.isEmpty() || working) {
            return;
        }
        AI ai = usableModel();
        if (ai == null) {
            return;
        }
        String text = description.getValue() == null ? "" : description.getValue().strip();
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, text.isEmpty()
                ? "No description: read what you can from the photos." : text);
        photos.forEach((name, data) -> message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg",
                name, data)));
        Map.Entry<String, byte[]> kept = photos.entrySet().iterator().next();
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        setWorking(true);
        status.setText(loc.getValue(NM_L.MSG_PHOTO_WORKING));
        status.setVisible(true);
        Thread.ofVirtual().name("kitchenware-photo").start(() -> {
            try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                DiaryAssistantService.CookwareAnswer answer = assistantService.cookwareFromPhotos(ai, message,
                        kept.getKey(), kept.getValue(), (name, arguments) -> { },
                        () -> cancelled || ui.isClosing());
                onPage(ui, () -> finish(answer));
            } catch (Exception e) {
                log.warn("Reading cookware from photos failed", e);
                String error = InferenceErrors.messageOf(loc, e);
                onPage(ui, () -> {
                    status.setText(loc.getValue(NM_L.MSG_KITCHENWARE_NOTHING_SAVED).formatted(error));
                    setWorking(false);
                });
            }
        });
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "answer", type = DiaryAssistantService.CookwareAnswer.class)})
    private void finish(DiaryAssistantService.CookwareAnswer answer) {
        setWorking(false);
        if (answer.saved().isEmpty()) {
            status.setText(loc.getValue(NM_L.MSG_KITCHENWARE_NOTHING_SAVED).formatted(answer.text()));
            return;
        }
        if (!answer.text().isBlank()) {
            Notification.show(answer.text(), 8000, Notification.Position.BOTTOM_START);
        }
        close();
        onSaved.accept(answer.saved());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "working", type = boolean.class)})
    private void setWorking(boolean working) {
        this.working = working;
        read.setEnabled(!working && !photos.isEmpty());
        upload.setVisible(!working);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean isWorking() {
        return working;
    }

    /** Runs the change on the page while it is open. */
    private static void onPage(UI ui, Runnable change) {
        try {
            ui.access(() -> {
                change.run();
                UIPushGuard.push(ui);
            });
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }

    /** For tests: adds photos as if uploaded, writes the description and sends them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "pictures", type = Map.class),
                    @APIParameter(name = "text", type = String.class)})
    public void readForTest(Map<String, byte[]> pictures, String text) {
        pictures.forEach(this::addPhoto);
        description.setValue(text);
        start();
    }

    /** For tests: what the dialog says. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String statusForTest() {
        return status.getText();
    }
}
