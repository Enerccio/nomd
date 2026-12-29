package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.ProposedChanges;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.messages.MessageInput;
import com.vaadin.flow.component.messages.MessageList;
import com.vaadin.flow.component.messages.MessageListItem;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The recipe assistant beside a recipe being edited: the user tells it what goes in (with photos of the scale, a package
 * or the pot) and the language model changes the recipe in the editor: ingredients, final weight, portions and name.
 * The dialog does not block the page, so the recipe is seen changing; the user saves it as any change. The
 * conversation is kept with the recipe (RecipeChatService), so it is there when the recipe is opened again, until the
 * user clears it.
 */
@Configurable(preConstruction = true)
public class RecipeAssistantDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(RecipeAssistantDialog.class);
    private static final int THUMBNAIL_SIDE = 160;
    private static final int USER_COLOR = 1;
    private static final int ASSISTANT_COLOR = 3;

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private RecipeChatService recipeChatService;
    @Autowired
    private ResourceService resourceService;

    @Autowired
    private User currentUser;

    private final Supplier<Food> recipe;
    private final Supplier<DiaryAssistantService.RecipeDraft> draft;
    private final Consumer<DiaryAssistantService.RecipeDraft> apply;
    private final Map<String, LLMAttachment> photos = new LinkedHashMap<>();
    private final Map<String, Documents.Document> documents = new LinkedHashMap<>();
    private final Upload upload = new Upload();
    private final Div thumbnails = new Div();
    private final MessageList messages = new MessageList();
    private final MessageInput input = new MessageInput();
    private final Button stop = new Button();
    private final ProposedChanges proposals = new ProposedChanges();
    private final List<LLMChatMessage> conversation = new ArrayList<>();
    private volatile boolean cancelled;
    private volatile boolean working;

    /**
     * @param recipe the recipe edited, as it is now
     * @param draft  the recipe as it stands in the editor
     * @param apply  puts the recipe the assistant changed into the editor
     */
    public RecipeAssistantDialog(Supplier<Food> recipe, Supplier<DiaryAssistantService.RecipeDraft> draft,
                                 Consumer<DiaryAssistantService.RecipeDraft> apply) {
        this.recipe = recipe;
        this.draft = draft;
        this.apply = apply;
        setHeaderTitle(loc.getValue(NM_L.LABEL_RECIPE_ASSISTANT));
        addClassName(NomdCssStyles.RECIPE_ASSISTANT);
        setModal(false);
        setDraggable(true);
        setResizable(true);
        setCloseOnOutsideClick(false);
        setWidth("min(30em, calc(100vw - 1em))");
        // beside the recipe, not over it
        setTop("7.5em");
        setLeft("max(0.5em, calc(100vw - 31.5em))");

        Span hint = new Span(loc.getValue(NM_L.MSG_RECIPE_ASSISTANT_HINT) + " " + loc.getValue(NM_L.MSG_PDF_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        messages.setMarkdown(true);
        messages.addClassName(NomdCssStyles.RECIPE_ASSISTANT_MESSAGES);
        upload.setUploadHandler(new InMemoryUploadHandler((metadata, data) -> addPhoto(metadata.fileName(), data)));
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif", ".pdf");
        upload.setMaxFileSize(30 * 1024 * 1024);
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS_OR_PDF), VaadinIcon.CAMERA.create()));
        upload.addFileRemovedListener(e -> {
            photos.remove(e.getFileName());
            documents.remove(e.getFileName());
            showThumbnails();
        });
        upload.addClassName(NomdCssStyles.PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(getElement(), upload.getElement());
        thumbnails.addClassName(NomdCssStyles.PHOTO_THUMBNAILS);
        input.setTooltipText(loc.getValue(NM_L.MSG_RECIPE_ASSISTANT_PLACEHOLDER));
        input.addSubmitListener(e -> send(e.getValue()));
        input.setWidthFull();
        stop.setIcon(VaadinIcon.STOP.create());
        stop.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        stop.setTooltipText(loc.getValue(L.LABEL_STOP));
        stop.setVisible(false);
        stop.addClickListener(e -> cancelled = true);
        Div send = new Div(input, stop);
        send.addClassName(NomdCssStyles.RECIPE_ASSISTANT_SEND);
        Div content = new Div(hint, messages, proposals, upload, thumbnails, send);
        content.addClassName(NomdCssStyles.RECIPE_ASSISTANT_CONTENT);
        add(content);
        Button clear = new Button(loc.getValue(L.LABEL_CLEAR), e -> clear());
        clear.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        getFooter().add(clear, new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        restore();
    }

    /** The conversation kept for the recipe, shown again and sent with the next turn. */
    private void restore() {
        try {
            List<MessageListItem> items = new ArrayList<>();
            for (RecipeChat.Message kept : recipeChatService.load(RecipeChatService.keyOf(recipe.get()))) {
                boolean user = "user".equals(kept.role());
                String said = kept.text() == null ? "" : kept.text();
                Instant at = parse(kept.at());
                if (user) {
                    conversation.add(LLMChatMessage.of(LLMRole.USER, said.isEmpty() && kept.photos() > 0
                            ? "(Photos only: add what they show.)" : said));
                    MessageListItem item = userItem(said + (kept.photos() == 0 ? "" : (said.isEmpty() ? "" : "\n\n")
                            + "*" + String.format(loc.getLocale(), loc.getValue(NM_L.MSG_RECIPE_PHOTOS_SENT),
                            kept.photos()) + "*"));
                    item.setTime(at);
                    item.setAttachments(keptPhotos(kept));
                    items.add(item);
                } else {
                    conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, said));
                    MessageListItem item = assistantItem(said.isBlank() ? "–" : said);
                    item.setTime(at);
                    items.add(item);
                }
            }
            messages.setItems(items);
        } catch (Exception e) {
            log.warn("The recipe assistant's conversation was not read", e);
        }
    }

    /** The photos of a kept message, small; those in the trash are left out. */
    private List<MessageListItem.Attachment> keptPhotos(RecipeChat.Message kept) throws Exception {
        List<MessageListItem.Attachment> shown = new ArrayList<>();
        for (String uuid : kept.images() == null ? List.<String>of() : kept.images()) {
            Resource image = resourceService.findImage(uuid);
            if (image != null) {
                try {
                    shown.add(thumbnail(image.getOriginalName(), resourceService.getResourceData(image)));
                } catch (IOException e) {
                    log.debug("No thumbnail of {}", image.getOriginalName(), e);
                }
            }
        }
        return shown;
    }

    private static MessageListItem.Attachment thumbnail(String name, byte[] data) throws IOException {
        return new MessageListItem.Attachment(name, "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(
                PhotoLogDialog.scaled(data, THUMBNAIL_SIDE)), "image/jpeg");
    }

    private static Instant parse(String at) {
        try {
            return at == null ? Instant.now() : Instant.parse(at);
        } catch (RuntimeException e) {
            return Instant.now();
        }
    }

    /** Starts the conversation over: it is forgotten here and in what is kept. */
    private void clear() {
        if (working) {
            return;
        }
        try {
            recipeChatService.clear(RecipeChatService.keyOf(recipe.get()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        conversation.clear();
        proposals.clear();
        messages.setItems(List.of());
    }

    private void addPhoto(String name, byte[] data) {
        if (Documents.isPdf(data)) {
            try {
                documents.put(name, Documents.read(name, data));
            } catch (IOException e) {
                Notification.warning(loc.getValue(NM_L.ERROR_NOT_A_PDF).formatted(name));
                return;
            }
            showThumbnails();
            return;
        }
        try {
            photos.put(name, LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", name,
                    PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE)));
        } catch (IOException e) {
            Notification.warning(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
            return;
        }
        showThumbnails();
    }

    private void showThumbnails() {
        thumbnails.removeAll();
        for (LLMAttachment photo : photos.values()) {
            try {
                Image image = new Image("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(
                        PhotoLogDialog.scaled(photo.getData(), THUMBNAIL_SIDE)), photo.getName());
                image.addClassName(NomdCssStyles.PHOTO_THUMBNAIL);
                thumbnails.add(image);
            } catch (IOException e) {
                log.debug("No thumbnail of {}", photo.getName(), e);
            }
        }
        documents.values().forEach(document -> thumbnails.add(PhotoLogDialog.documentChip(loc, document)));
    }

    /** The user's message with the photos and documents picked since the last one. */
    private void send(String text) {
        String said = text == null ? "" : text.strip();
        if (working || said.isEmpty() && photos.isEmpty() && documents.isEmpty()) {
            return;
        }
        AI ai = usableModel();
        if (ai == null) {
            return;
        }
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, said.isEmpty()
                ? photos.isEmpty() ? Documents.ONLY : "(Photos only: add what they show.)"
                : said);
        photos.values().forEach(message::addAttachment);
        Documents.addTo(message, documents.values());
        StringBuilder shown = new StringBuilder(said);
        if (!photos.isEmpty()) {
            shown.append(shown.isEmpty() ? "" : "\n\n").append('*').append(String.format(loc.getLocale(),
                    loc.getValue(NM_L.MSG_RECIPE_PHOTOS_SENT), photos.size())).append('*');
        }
        for (Documents.Document document : documents.values()) {
            shown.append(shown.isEmpty() ? "" : "\n\n").append('*').append(document.name()).append('*');
        }
        List<MessageListItem.Attachment> pictures = new ArrayList<>();
        for (LLMAttachment photo : photos.values()) {
            try {
                pictures.add(thumbnail(photo.getName(), photo.getData()));
            } catch (IOException e) {
                log.debug("No thumbnail of {}", photo.getName(), e);
            }
        }
        photos.clear();
        documents.clear();
        upload.clearFileList();
        showThumbnails();
        conversation.add(message);
        List<MessageListItem> items = new ArrayList<>(messages.getItems());
        MessageListItem question = userItem(shown.toString());
        question.setAttachments(pictures);
        items.add(question);
        MessageListItem answer = assistantItem("*" + loc.getValue(NM_L.MSG_RECIPE_ASSISTANT_WORKING) + "*");
        answer.addClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
        items.add(answer);
        messages.setItems(items);
        JavascriptLibrary.scrollToBottomAfterLayout(messages.getElement());
        List<LLMChatMessage> history = List.copyOf(conversation);
        DiaryAssistantService.RecipeDraft before = draft.get();
        Food edited = recipe.get();
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        setWorking(true);
        Thread.ofVirtual().name("recipe-assistant").start(() -> {
            try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                DiaryAssistantService.RecipeAnswer result = assistantService.recipeTurn(ai, edited, before, history,
                        (name, arguments) -> onPage(ui, () -> answer.setText("*" + loc.getValue(
                                NM_L.MSG_CHAT_LOOKING_UP).formatted(DiaryAssistantService.describeCall(name,
                                arguments)) + "*")),
                        () -> cancelled || ui.isClosing());
                onPage(ui, () -> {
                    conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, result.text()));
                    answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
                    answer.setText(result.text().isBlank() ? "–" : result.text());
                    answer.setTime(Instant.now());
                    apply.accept(result.draft());
                    proposals.propose(result.changes());
                    JavascriptLibrary.scrollToBottomAfterLayout(messages.getElement());
                });
            } catch (CancellationException e) {
                onPage(ui, () -> takeBack(message, answer, null));
            } catch (Exception e) {
                log.warn("The recipe assistant failed", e);
                String error = InferenceErrors.messageOf(loc, e);
                onPage(ui, () -> takeBack(message, answer,
                        loc.getValue(NM_L.ERROR_RECIPE_ASSISTANT_FAILED).formatted(error)));
            } finally {
                onPage(ui, () -> setWorking(false));
            }
        });
    }

    /** The model to ask, {@code null} (and the user told why) when there is none or it does not take the photos. */
    private AI usableModel() {
        try {
            AI ai = assistantService.model(AssistantTask.RECIPE);
            if (ai == null) {
                Notification.warning(loc.getValue(NM_L.ERROR_NO_MODEL));
                return null;
            }
            if (PhotoLogDialog.needImages(photos, documents) && !ai.isMultimodal()) {
                Notification.warning(loc.getValue(NM_L.ERROR_MODEL_NOT_MULTIMODAL).formatted(ai.getName()));
                return null;
            }
            return ai;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** A message without an answer leaves the conversation; the error, if any, shows in its place. */
    private void takeBack(LLMChatMessage message, MessageListItem answer, String error) {
        conversation.remove(message);
        answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
        if (error != null) {
            answer.addClassNames(NomdCssStyles.DIARY_CHAT_ERROR);
            answer.setText(error);
        } else {
            List<MessageListItem> items = new ArrayList<>(messages.getItems());
            items.remove(answer);
            messages.setItems(items);
        }
    }

    private void setWorking(boolean value) {
        working = value;
        if (value) {
            cancelled = false;
        }
        stop.setVisible(value);
        input.setEnabled(!value);
    }

    private MessageListItem userItem(String text) {
        String fullName = currentUser.getFullName();
        MessageListItem item = new MessageListItem(text, Instant.now(),
                fullName == null || fullName.isBlank() ? currentUser.getLogin() : fullName);
        item.setUserColorIndex(USER_COLOR);
        return item;
    }

    private MessageListItem assistantItem(String text) {
        MessageListItem item = new MessageListItem(text, Instant.now(), loc.getValue(NM_L.LABEL_ASSISTANT));
        item.setUserColorIndex(ASSISTANT_COLOR);
        item.setUserAbbreviation("AI");
        return item;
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

    /** Whether the model is answering. */
    public boolean isWorking() {
        return working;
    }

    /** For tests: adds photos as if uploaded and sends the text. */
    public void sendForTest(Map<String, byte[]> pictures, String text) {
        pictures.forEach(this::addPhoto);
        send(text);
    }

    /** For tests: the conversation as sent. */
    public List<LLMChatMessage> conversationForTest() {
        return List.copyOf(conversation);
    }
}
