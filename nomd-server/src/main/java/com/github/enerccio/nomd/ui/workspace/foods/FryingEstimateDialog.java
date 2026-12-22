package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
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
import java.util.Map;
import java.util.function.Consumer;

/**
 * Asking the language model for a deep frying's crumbs left in the oil and the oil lost otherwise: photos (the oil and
 * its sediment, the skimmer, the fried food) and words, with the recipe and its oil weights. The estimate goes into the
 * recipe's frying fields; nothing is saved until the recipe is.
 */
@Configurable(preConstruction = true)
public class FryingEstimateDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(FryingEstimateDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    private final DiaryAssistantService.RecipeDraft draft;
    private final DiaryAssistantService.FryingDraft frying;
    private final Consumer<DiaryAssistantService.FryingEstimate> onEstimate;
    private final Map<String, byte[]> photos = new LinkedHashMap<>();
    private final Upload upload = new Upload();
    private final Div picked = new Div();
    private final TextArea description = new TextArea();
    private final Div status = new Div();
    private final Button ask = new Button();
    private volatile boolean working;
    private volatile boolean cancelled;

    public FryingEstimateDialog(DiaryAssistantService.RecipeDraft draft, DiaryAssistantService.FryingDraft frying,
                                Consumer<DiaryAssistantService.FryingEstimate> onEstimate) {
        this.draft = draft;
        this.frying = frying;
        this.onEstimate = onEstimate;
        create();
    }

    private void create() {
        setHeaderTitle(loc.getValue(NM_L.LABEL_ESTIMATE_WITH_AI));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        Div hint = new Div(loc.getValue(NM_L.MSG_FRYING_ESTIMATE_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        upload.setUploadHandler(new InMemoryUploadHandler((metadata, data) -> addPhoto(metadata.fileName(), data)));
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS), VaadinIcon.CAMERA.create()));
        upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(getElement(), upload.getElement());
        description.setLabel(loc.getValue(L.LABEL_DESCRIPTION));
        description.setWidthFull();
        status.addClassName(NomdCssStyles.DASHBOARD_HINT);
        status.setVisible(false);
        add(hint, upload, picked, description, status);
        ask.setText(loc.getValue(NM_L.LABEL_ESTIMATE_WITH_AI));
        ask.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        ask.addClickListener(e -> start());
        Button close = new Button(loc.getValue(L.LABEL_CANCEL), e -> {
            cancelled = true;
            close();
        });
        getFooter().add(close, ask);
        DialogShortcuts.submitWith(ask);
        addDialogCloseActionListener(e -> {
            cancelled = true;
            close();
        });
    }

    private void addPhoto(String name, byte[] data) {
        try {
            photos.put(name, PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE));
        } catch (IOException e) {
            Notification.show(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
            return;
        }
        picked.setText(String.join(", ", photos.keySet()));
    }

    /** The model to ask, {@code null} (and the user told why) when there is none or it does not take the photos. */
    private AI usableModel() {
        try {
            AI ai = assistantService.model(AssistantTask.FRYING);
            if (ai == null) {
                Notification.show(loc.getValue(NM_L.ERROR_NO_MODEL));
                return null;
            }
            if (!photos.isEmpty() && !ai.isMultimodal()) {
                Notification.show(loc.getValue(NM_L.ERROR_MODEL_NOT_MULTIMODAL).formatted(ai.getName()));
                return null;
            }
            return ai;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** Sends the photos and the words; the model answers on a thread of its own, in the page's request scope. */
    private void start() {
        if (working) {
            return;
        }
        if (frying.before() == null || frying.after() == null) {
            status.setText(loc.getValue(NM_L.MSG_FRYING_WEIGH));
            status.setVisible(true);
            return;
        }
        AI ai = usableModel();
        if (ai == null) {
            return;
        }
        String text = description.getValue() == null ? "" : description.getValue().strip();
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, text.isEmpty()
                ? "No description: estimate from what you have." : text);
        photos.forEach((name, data) -> message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg",
                name, data)));
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        setWorking(true);
        status.setText(loc.getValue(photos.isEmpty() ? NM_L.MSG_FRYING_WORKING : NM_L.MSG_PHOTO_WORKING));
        status.setVisible(true);
        Thread.ofVirtual().name("frying-estimate").start(() -> {
            try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                DiaryAssistantService.FryingEstimate estimate = assistantService.estimateFrying(ai, draft, frying,
                        message, (name, arguments) -> { }, () -> cancelled || ui.isClosing());
                onPage(ui, () -> finish(estimate));
            } catch (Exception e) {
                log.warn("Estimating the frying failed", e);
                String error = InferenceErrors.messageOf(loc, e);
                onPage(ui, () -> {
                    status.setText(loc.getValue(NM_L.ERROR_ESTIMATE_FAILED).formatted(error));
                    setWorking(false);
                });
            }
        });
    }

    private void finish(DiaryAssistantService.FryingEstimate estimate) {
        setWorking(false);
        if (estimate.crumbs() == null || estimate.loss() == null) {
            status.setText(loc.getValue(NM_L.MSG_FRYING_NO_ESTIMATE).formatted(estimate.text()));
            return;
        }
        if (estimate.text() != null && !estimate.text().isBlank()) {
            Notification.show(estimate.text(), 8000, Notification.Position.BOTTOM_START);
        }
        close();
        onEstimate.accept(estimate);
    }

    private void setWorking(boolean working) {
        this.working = working;
        ask.setEnabled(!working);
        upload.setVisible(!working);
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

    /** For tests: writes the words and asks. */
    public void askForTest(String text) {
        description.setValue(text);
        start();
    }

    /** For tests: whether the model is working. */
    public boolean isWorking() {
        return working;
    }

    /** For tests: what the dialog says. */
    public String statusForTest() {
        return status.getText();
    }
}
