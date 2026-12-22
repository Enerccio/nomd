package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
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
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.LabReportService;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Reading a blood test report from the lab's PDF or photos of its pages: the language model fills a report, which the
 * dialog hands over unsaved for the user to check and save. A PDF with text goes to the model as its text (any model),
 * photos and scanned PDFs as pictures (a multimodal model).
 */
@Configurable(preConstruction = true)
@Extendable
public class BloodworkFilesDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(BloodworkFilesDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    private final BiConsumer<LabReport, List<LabReportService.NewFile>> onFilled;
    private final Map<String, byte[]> photos = new LinkedHashMap<>();
    private final Map<String, Documents.Document> documents = new LinkedHashMap<>();
    /** The PDFs as uploaded, kept with the report. */
    private final Map<String, byte[]> pdfs = new LinkedHashMap<>();
    private final Upload upload = new Upload();
    private final Div picked = new Div();
    private final TextArea description = new TextArea();
    private final Div status = new Div();
    private final Button read = new Button();
    private volatile boolean working;
    private volatile boolean cancelled;

    /** @param onFilled gets the report filled (not saved) and the files read, to keep with it */
    public BloodworkFilesDialog(BiConsumer<LabReport, List<LabReportService.NewFile>> onFilled) {
        this.onFilled = onFilled;
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "hint", type = Div.class),
                    @APILocals(name = "handler", type = InMemoryUploadHandler.class),
                    @APILocals(name = "close", type = Button.class)})
    private void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_REPORT_FROM_FILES));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        Div hint = new Div(loc.getValue(NM_L.MSG_LAB_FILES_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        InMemoryUploadHandler handler = new InMemoryUploadHandler((metadata, data) -> addFile(metadata.fileName(),
                data));
        upload.setUploadHandler(handler);
        upload.setAcceptedFileExtensions(".pdf", ".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS_OR_PDF), VaadinIcon.UPLOAD.create()));
        upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(getElement(), upload.getElement());
        description.setLabel(loc.getValue(L.LABEL_DESCRIPTION));
        description.setWidthFull();
        status.addClassName(NomdCssStyles.DASHBOARD_HINT);
        status.setVisible(false);
        add(hint, upload, picked, description, status);
        read.setText(loc.getValue(NM_L.LABEL_READ_REPORT));
        read.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        read.addClickListener(e -> start());
        read.setEnabled(false);
        Button close = new Button(loc.getValue(L.LABEL_CANCEL), e -> {
            cancelled = true;
            close();
        });
        getFooter().add(close, read);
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
            locals = {@APILocals(name = "e", type = IOException.class),
                    @APILocals(name = "names", type = List.class)})
    private void addFile(String name, byte[] data) {
        if (Documents.isPdf(data)) {
            try {
                documents.put(name, Documents.read(name, data));
                pdfs.put(name, data);
            } catch (IOException e) {
                Notification.show(loc.getValue(NM_L.ERROR_NOT_A_PDF).formatted(name));
                return;
            }
        } else {
            try {
                photos.put(name, PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE));
            } catch (IOException e) {
                Notification.show(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
                return;
            }
        }
        List<String> names = new ArrayList<>(documents.keySet());
        names.addAll(photos.keySet());
        picked.setText(String.join(", ", names));
        read.setEnabled(!working);
    }

    /** Whether the model must see pictures: photos, or a PDF without text. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    private boolean needImages() {
        return !photos.isEmpty() || documents.values().stream().anyMatch(Documents.Document::scanned);
    }

    /** The model to ask, {@code null} (and the user told why) when there is none or it cannot see the pictures. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = AI.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "e", type = Exception.class)})
    private AI usableModel() {
        try {
            AI ai = assistantService.model(AssistantTask.BLOODWORK);
            if (ai == null) {
                Notification.show(loc.getValue(NM_L.ERROR_NO_MODEL));
                return null;
            }
            if (needImages() && !ai.isMultimodal()) {
                Notification.show(loc.getValue(NM_L.ERROR_MODEL_NOT_MULTIMODAL).formatted(ai.getName()));
                return null;
            }
            return ai;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** Sends the files and the description; the model answers on a thread of its own, in the page's request scope. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "text", type = String.class),
                    @APILocals(name = "message", type = LLMChatMessage.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class)})
    private void start() {
        if (photos.isEmpty() && documents.isEmpty() || working) {
            return;
        }
        AI ai = usableModel();
        if (ai == null) {
            return;
        }
        String text = description.getValue() == null ? "" : description.getValue().strip();
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, text.isEmpty()
                ? "Transcribe this blood test report." : text);
        Documents.addTo(message, documents.values());
        photos.forEach((name, data) -> message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg",
                name, data)));
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        setWorking(true);
        status.setText(loc.getValue(NM_L.MSG_LAB_WORKING));
        status.setVisible(true);
        Thread.ofVirtual().name("bloodwork-files").start(() -> {
            try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                DiaryAssistantService.LabReportAnswer answer = assistantService.labReportFromDocuments(ai, message,
                        (name, arguments) -> { }, () -> cancelled || ui.isClosing());
                onPage(ui, () -> finish(answer));
            } catch (Exception e) {
                log.warn("Reading a blood test report failed", e);
                String error = InferenceErrors.messageOf(loc, e);
                onPage(ui, () -> {
                    status.setText(loc.getValue(NM_L.MSG_LAB_NOTHING_FILLED).formatted(error));
                    setWorking(false);
                });
            }
        });
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "answer", type = DiaryAssistantService.LabReportAnswer.class)},
            locals = {@APILocals(name = "files", type = List.class)})
    private void finish(DiaryAssistantService.LabReportAnswer answer) {
        setWorking(false);
        if (answer.report() == null) {
            status.setText(loc.getValue(NM_L.MSG_LAB_NOTHING_FILLED).formatted(answer.text()));
            return;
        }
        if (!answer.text().isBlank()) {
            Notification.show(answer.text(), 8000, Notification.Position.BOTTOM_START);
        }
        close();
        List<LabReportService.NewFile> files = new ArrayList<>();
        pdfs.forEach((name, data) -> files.add(new LabReportService.NewFile(name, data)));
        photos.forEach((name, data) -> files.add(new LabReportService.NewFile(name, data)));
        onFilled.accept(answer.report(), files);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "working", type = boolean.class)})
    private void setWorking(boolean working) {
        this.working = working;
        read.setEnabled(!working && !(photos.isEmpty() && documents.isEmpty()));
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

    /** For tests: adds files as if uploaded, writes the description and sends them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "files", type = Map.class),
                    @APIParameter(name = "text", type = String.class)})
    public void readForTest(Map<String, byte[]> files, String text) {
        files.forEach(this::addFile);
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
