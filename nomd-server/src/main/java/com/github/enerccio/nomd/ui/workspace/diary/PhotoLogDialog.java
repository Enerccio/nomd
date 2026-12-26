package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.assistant.ReceiptPictures;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.workspace.inventory.StockNotices;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.messages.MessageInput;
import com.vaadin.flow.component.messages.MessageList;
import com.vaadin.flow.component.messages.MessageListItem;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/**
 * Logging food from photos: the user adds photos of the meal (and of its packaging or label) and, if they like, what
 * and how much it was; the language model finds the foods (creating a packaged one from its label when it is missing)
 * and proposes the entries. The user talks the proposal over with the model, removes an entry, and adds it to the diary
 * or discards it. Nothing is logged before that; the foods created stay.
 * <p>
 * Without a day (the Foods section) the dialog only finds the foods of the photos and creates the missing ones.
 */
@Configurable(preConstruction = true)
@Extendable
public class PhotoLogDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(PhotoLogDialog.class);

    /** The longest side of a photo sent to the model (larger costs more and does not help). */
    public static final int MAX_SIDE = 1568;
    private static final int THUMBNAIL_SIDE = 160;
    private static final int USER_COLOR = 1;
    private static final int ASSISTANT_COLOR = 3;

    /** The text that goes with the photos when the user wrote nothing. */
    static final String NO_DESCRIPTION = "What did I eat? (no description)";
    /** The text that goes with the photos in the Foods section when the user wrote nothing. */
    static final String NO_FOODS_DESCRIPTION = "Find these foods and create the missing ones (no description)";

    @Autowired
    private StockService stockService;

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private User currentUser;

    @Autowired
    private FoodService foodService;

    private final LocalDate day;
    private final Runnable onSaved;
    private final Consumer<Food> openFood;
    private final Grid<Food> createdGrid = new Grid<>();
    private final Div createdBox = new Div();
    private final List<Food> created = new ArrayList<>();
    private final Map<String, LLMAttachment> photos = new LinkedHashMap<>();
    private final Map<String, Documents.Document> documents = new LinkedHashMap<>();
    private final Div thumbnails = new Div();
    private final Upload upload = new Upload();
    private final TextArea description = new TextArea();
    private final Select<String> group = new Select<>();
    private final Button propose = new Button();
    private final Span status = new Span();
    private final MessageList messages = new MessageList();
    private final MessageInput input = new MessageInput();
    private final Grid<DiaryAssistantService.Proposed> grid = new Grid<>();
    private final Span total = new Span();
    private final Button accept = new Button();
    private final Button stop = new Button();
    private final Div talk = new Div();
    private final List<LLMChatMessage> conversation = new ArrayList<>();
    private List<DiaryAssistantService.Proposed> proposal = List.of();
    private volatile boolean cancelled;
    private boolean working;

    /**
     * @param mealGroup the key of the group the entries go to at first ({@code null}: Other)
     */
    public PhotoLogDialog(LocalDate day, String mealGroup, Runnable onSaved) {
        this(day, mealGroup, onSaved, null);
    }

    /**
     * The dialog of the Foods section: finds the foods of the photos and creates the missing ones, nothing logged.
     *
     * @param onChanged runs on closing when foods were created
     * @param openFood  opens a created food (the dialog closes)
     */
    public PhotoLogDialog(Runnable onChanged, Consumer<Food> openFood) {
        this(null, null, onChanged, openFood);
    }

    private PhotoLogDialog(LocalDate day, String mealGroup, Runnable onSaved, Consumer<Food> openFood) {
        this.day = day;
        this.onSaved = onSaved;
        this.openFood = openFood;
        addClassName(NomdCssStyles.PHOTO_DIALOG);
        setHeaderTitle(loc.getValue(day == null ? NM_L.LABEL_FOODS_FROM_PHOTOS : NM_L.LABEL_ADD_FROM_PHOTO));
        setWidth("min(64rem, 96vw)");
        setCloseOnOutsideClick(false);
        create(mealGroup);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "mealGroup", type = String.class)},
            locals = {@APILocals(name = "names", type = Map.class),
                    @APILocals(name = "setting", type = UserSetting.class),
                    @APILocals(name = "g", type = MealGroup.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "keys", type = List.class),
                    @APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "handler", type = InMemoryUploadHandler.class),
                    @APILocals(name = "request", type = Div.class),
                    @APILocals(name = "proposalTitle", type = Span.class),
                    @APILocals(name = "createdTitle", type = Span.class),
                    @APILocals(name = "createdHint", type = Span.class),
                    @APILocals(name = "content", type = Div.class),
                    @APILocals(name = "discard", type = Button.class),
                    @APILocals(name = "actions", type = HorizontalLayout.class)})
    private void create(String mealGroup) {
        Map<String, String> names = new LinkedHashMap<>();
        try {
            UserSetting setting = settingService.getOrCreate(UserSetting.class);
            for (MealGroup g : setting.getMealGroups()) {
                names.put(g.key(), g.name());
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        List<String> keys = new ArrayList<>(names.keySet());
        keys.add("");
        group.setItems(keys);
        group.setItemLabelGenerator(key -> key.isEmpty() ? loc.getValue(NM_L.LABEL_OTHER) : names.get(key));
        group.setLabel(loc.getValue(NM_L.LABEL_GROUP));
        group.setValue(mealGroup != null && names.containsKey(mealGroup) ? mealGroup : "");

        boolean foods = day == null;
        Span hint = new Span(loc.getValue(foods ? NM_L.MSG_FOOD_PHOTO_HINT : NM_L.MSG_PHOTO_HINT) + " "
                + loc.getValue(NM_L.MSG_PDF_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        InMemoryUploadHandler handler = new InMemoryUploadHandler((metadata, data) -> addPhoto(metadata.fileName(), data));
        upload.setUploadHandler(handler);
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif", ".pdf");
        upload.setMaxFileSize(30 * 1024 * 1024);
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS_OR_PDF), VaadinIcon.CAMERA.create()));
        upload.addFileRemovedListener(e -> removePhoto(e.getFileName()));
        upload.addClassName(NomdCssStyles.PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(getElement(), upload.getElement());
        thumbnails.addClassName(NomdCssStyles.PHOTO_THUMBNAILS);
        description.setLabel(loc.getValue(L.LABEL_DESCRIPTION));
        description.setPlaceholder(loc.getValue(foods ? NM_L.MSG_FOOD_PHOTO_DESCRIPTION_PLACEHOLDER
                : NM_L.MSG_PHOTO_DESCRIPTION_PLACEHOLDER));
        description.setWidthFull();
        description.setMaxHeight("8em");
        propose.setText(loc.getValue(NM_L.LABEL_PROPOSE));
        propose.setIcon(VaadinIcon.MAGIC.create());
        propose.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        propose.addClickListener(e -> start());
        status.addClassName(NomdCssStyles.DIARY_NOTE_STATUS);
        stop.setIcon(VaadinIcon.STOP.create());
        stop.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        stop.setTooltipText(loc.getValue(L.LABEL_STOP));
        stop.setVisible(false);
        stop.addClickListener(e -> cancelled = true);
        Div request = new Div(hint, upload, thumbnails, description, new Div(propose, stop, status));
        request.addClassName(NomdCssStyles.PHOTO_REQUEST);

        messages.setMarkdown(true);
        messages.addClassName(NomdCssStyles.PHOTO_MESSAGES);
        input.addSubmitListener(e -> say(e.getValue()));
        input.setTooltipText(loc.getValue(foods ? NM_L.MSG_FOOD_PHOTO_REPLY_PLACEHOLDER
                : NM_L.MSG_PHOTO_REPLY_PLACEHOLDER));
        Span proposalTitle = new Span(loc.getValue(NM_L.LABEL_PROPOSAL));
        proposalTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        // the name takes the room and wraps; the numbers are as wide as they need
        grid.addColumn(p -> p.food().displayName(loc.getCurrentLanguage().code())).setHeader(loc.getValue(NM_L.LABEL_FOOD)).setFlexGrow(1);
        grid.addColumn(DiaryAssistantService.Proposed::amountText).setHeader(loc.getValue(NM_L.LABEL_AMOUNT))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> number(p.value(Nutrient.ENERGY))).setHeader("kcal").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> number(p.value(Nutrient.PROTEIN))).setHeader(loc.getValue(NM_L.LABEL_PROTEIN_SHORT))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> number(p.value(Nutrient.CARBS))).setHeader(loc.getValue(NM_L.LABEL_CARBS_SHORT))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(p -> number(p.value(Nutrient.FAT))).setHeader(loc.getValue(NM_L.LABEL_FAT_SHORT))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(this::removeButton).setFlexGrow(0).setWidth("3.5em");
        grid.setItemDetailsRenderer(new com.vaadin.flow.data.renderer.TextRenderer<>(p -> p.note() == null ? "" : p.note()));
        grid.setDetailsVisibleOnClick(false);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_NO_BORDER, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        total.addClassName(NomdCssStyles.PHOTO_TOTAL);

        Span createdTitle = new Span(loc.getValue(NM_L.LABEL_CREATED_FOODS));
        createdTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Span createdHint = new Span(loc.getValue(foods ? NM_L.MSG_NO_FOODS_CREATED : NM_L.MSG_FOOD_PHOTO_CREATED_HINT));
        createdHint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        createdGrid.addColumn(food -> food.displayName(loc.getCurrentLanguage().code())).setHeader(loc.getValue(NM_L.LABEL_FOOD)).setFlexGrow(1);
        createdGrid.addColumn(Food::getBrand).setHeader(loc.getValue(NM_L.LABEL_BRAND)).setAutoWidth(true)
                .setFlexGrow(0);
        createdGrid.addColumn(this::energy).setHeader(loc.getValue(NM_L.LABEL_ENERGY_PER_100_G)).setAutoWidth(true)
                .setFlexGrow(0);
        createdGrid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_NO_BORDER,
                GridVariant.LUMO_WRAP_CELL_CONTENT);
        createdGrid.setAllRowsVisible(true);
        createdGrid.addItemClickListener(e -> openCreated(e.getItem()));
        createdBox.add(createdTitle, createdHint, createdGrid);
        createdBox.setVisible(foods);
        if (foods) {
            talk.add(messages, input, createdBox);
        } else {
            talk.add(messages, input, proposalTitle, grid, total, createdBox);
        }
        talk.addClassName(NomdCssStyles.PHOTO_TALK);
        talk.setVisible(false);

        Div content = new Div(request, talk);
        content.addClassName(NomdCssStyles.PHOTO_CONTENT);
        add(content);

        Button discard = new Button(loc.getValue(foods ? L.LABEL_CLOSE : NM_L.LABEL_DISCARD), e -> closeDialog());
        accept.setText(loc.getValue(NM_L.LABEL_ADD_TO_DIARY));
        accept.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        accept.addClickListener(e -> acceptProposal());
        accept.setEnabled(false);
        if (foods) {
            getFooter().add(discard);
        } else {
            // one row aligned on the text's baseline: the footer centres its items, which puts buttons beside a field
            // with a label higher than the field
            HorizontalLayout actions = new HorizontalLayout(group, discard, accept);
            actions.setPadding(false);
            actions.setAlignItems(FlexComponent.Alignment.BASELINE);
            getFooter().add(actions);
        }
        // disabled once the dialog closes: a double click logs the proposal once
        DialogShortcuts.submitWith(accept);
        addDialogCloseActionListener(e -> closeDialog());
        updateButtons();
    }

    /** Closes without logging; the foods created are told about (the list shows them). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void closeDialog() {
        cancelled = true;
        close();
        if (!created.isEmpty() && onSaved != null) {
            onSaved.run();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "kcal", type = Double.class),
                    @APILocals(name = "e", type = Exception.class)})
    private String energy(Food food) {
        try {
            Double kcal = foodService.getNutrients(food).get(Nutrient.ENERGY);
            return kcal == null ? "" : number(kcal);
        } catch (Exception e) {
            log.debug("No energy of {}", food.getName(), e);
            return "";
        }
    }

    /** A created food clicked: opened where the dialog was asked to open it (the dialog closes). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "food", type = Food.class)})
    private void openCreated(Food food) {
        if (openFood == null || working) {
            return;
        }
        closeDialog();
        openFood.accept(food);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "value", type = double.class)})
    private String number(double value) {
        return NutrientFormat.format((double) Math.round(value), loc.getLocale());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            parameters = {@APIParameter(name = "entry", type = DiaryAssistantService.Proposed.class)},
            locals = {@APILocals(name = "remove", type = Button.class)})
    private Button removeButton(DiaryAssistantService.Proposed entry) {
        Button remove = new Button(VaadinIcon.TRASH.create(), e -> {
            List<DiaryAssistantService.Proposed> rest = new ArrayList<>(proposal);
            rest.remove(entry);
            showProposal(rest);
        });
        remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        remove.setEnabled(!working);
        return remove;
    }

    /** A photo picked: made small enough for the model, shown as a thumbnail; a PDF is read for the model. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "data", type = byte[].class)},
            locals = {@APILocals(name = "e", type = IOException.class)})
    protected void addPhoto(String name, byte[] data) {
        if (Documents.isPdf(data)) {
            try {
                documents.put(name, Documents.read(name, data));
            } catch (IOException e) {
                Notification.error(loc.getValue(NM_L.ERROR_NOT_A_PDF).formatted(name));
                return;
            }
            showThumbnails();
            updateButtons();
            return;
        }
        try {
            photos.put(name, LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", name, scaled(data, MAX_SIDE)));
        } catch (IOException e) {
            Notification.error(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
            return;
        }
        showThumbnails();
        updateButtons();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "name", type = String.class)})
    private void removePhoto(String name) {
        photos.remove(name);
        documents.remove(name);
        showThumbnails();
        updateButtons();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "photo", type = LLMAttachment.class),
                    @APILocals(name = "image", type = Image.class),
                    @APILocals(name = "e", type = IOException.class)})
    private void showThumbnails() {
        thumbnails.removeAll();
        for (LLMAttachment photo : photos.values()) {
            try {
                Image image = new Image("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(
                        scaled(photo.getData(), THUMBNAIL_SIDE)), photo.getName());
                image.addClassName(NomdCssStyles.PHOTO_THUMBNAIL);
                thumbnails.add(image);
            } catch (IOException e) {
                log.debug("No thumbnail of {}", photo.getName(), e);
            }
        }
        documents.values().forEach(document -> thumbnails.add(documentChip(loc, document)));
    }

    /** A document picked, as it is shown: its name and pages, and whether it is a scan. */
    public static Span documentChip(Localization loc, Documents.Document document) {
        Span chip = new Span(VaadinIcon.FILE_TEXT_O.create(), new Span(String.format(loc.getLocale(),
                loc.getValue(document.scanned() ? NM_L.MSG_DOCUMENT_SCANNED_CHIP : NM_L.MSG_DOCUMENT_CHIP),
                document.name(), document.pages())));
        chip.addClassName(NomdCssStyles.PHOTO_DOCUMENT);
        return chip;
    }

    /** Whether the photos or the documents (a scan) need a multimodal model. */
    public static boolean needImages(Map<String, LLMAttachment> photos, Map<String, Documents.Document> documents) {
        return !photos.isEmpty() || documents.values().stream().anyMatch(Documents.Document::scanned);
    }

    /** The photo of a receipt as {@link #scaled}, by its width: a long and narrow one stays readable. */
    public static byte[] scaledReceipt(byte[] data) throws IOException {
        BufferedImage source = ImageIO.read(new ByteArrayInputStream(data));
        if (source == null) {
            throw new IOException("Not an image");
        }
        return scaled(data, ReceiptPictures.longestSide(source.getWidth(), source.getHeight()));
    }

    /**
     * The image as a JPEG whose longest side is at most the given one, turned upright as its EXIF orientation says (a
     * phone stores a portrait photo sideways with a note to turn it).
     */
    public static byte[] scaled(byte[] data, int maxSide) throws IOException {
        BufferedImage source = ImageIO.read(new ByteArrayInputStream(data));
        if (source == null) {
            throw new IOException("Not an image");
        }
        int orientation = exifOrientation(data);
        double ratio = Math.min(1, (double) maxSide / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int height = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        boolean swapped = orientation >= 5 && orientation <= 8;
        BufferedImage target = new BufferedImage(swapped ? height : width, swapped ? width : height,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setColor(java.awt.Color.WHITE);
            graphics.fillRect(0, 0, target.getWidth(), target.getHeight());
            graphics.transform(upright(orientation, width, height));
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(target, "jpg", out);
        return out.toByteArray();
    }

    /** What turns an image of the size, stored with the EXIF orientation, upright. */
    static java.awt.geom.AffineTransform upright(int orientation, int width, int height) {
        java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform();
        switch (orientation) {
            case 2 -> { t.translate(width, 0); t.scale(-1, 1); }
            case 3 -> { t.translate(width, height); t.rotate(Math.PI); }
            case 4 -> { t.translate(0, height); t.scale(1, -1); }
            case 5 -> { t.rotate(Math.PI / 2); t.scale(1, -1); }
            case 6 -> { t.translate(height, 0); t.rotate(Math.PI / 2); }
            case 7 -> { t.scale(-1, 1); t.translate(-height, 0); t.translate(0, width); t.rotate(-Math.PI / 2); }
            case 8 -> { t.translate(0, width); t.rotate(-Math.PI / 2); }
            default -> { }
        }
        return t;
    }

    /** The EXIF orientation of a JPEG (1 to 8), 1 when it has none or it is not a JPEG. */
    static int exifOrientation(byte[] data) {
        try {
            if (data.length < 4 || (data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8) {
                return 1;
            }
            int at = 2;
            while (at + 4 <= data.length && (data[at] & 0xFF) == 0xFF) {
                int marker = data[at + 1] & 0xFF;
                int length = ((data[at + 2] & 0xFF) << 8) | (data[at + 3] & 0xFF);
                if (marker == 0xDA || marker == 0xD9) {
                    return 1;
                }
                if (marker == 0xE1 && at + 10 <= data.length && data[at + 4] == 'E' && data[at + 5] == 'x'
                        && data[at + 6] == 'i' && data[at + 7] == 'f') {
                    int tiff = at + 10;
                    boolean little = data[tiff] == 'I';
                    int ifd = tiff + read(data, tiff + 4, 4, little);
                    int entries = read(data, ifd, 2, little);
                    for (int i = 0; i < entries; i++) {
                        int entry = ifd + 2 + i * 12;
                        if (read(data, entry, 2, little) == 0x0112) {
                            int value = read(data, entry + 8, 2, little);
                            return value >= 1 && value <= 8 ? value : 1;
                        }
                    }
                    return 1;
                }
                at += 2 + length;
            }
        } catch (IndexOutOfBoundsException e) {
            // a broken header: shown as stored
        }
        return 1;
    }

    private static int read(byte[] data, int at, int size, boolean little) {
        int value = 0;
        for (int i = 0; i < size; i++) {
            int b = data[at + (little ? size - 1 - i : i)] & 0xFF;
            value = (value << 8) | b;
        }
        return value;
    }

    /** The first turn: the photos and the description. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class),
                    @APILocals(name = "first", type = LLMChatMessage.class)})
    private void start() {
        String text = description.getValue() == null ? "" : description.getValue().strip();
        if (photos.isEmpty() && documents.isEmpty() && text.isEmpty() || working || usableModel() == null) {
            return;
        }
        LLMChatMessage first = LLMChatMessage.of(LLMRole.USER, !text.isEmpty() ? text
                : day == null ? NO_FOODS_DESCRIPTION : NO_DESCRIPTION);
        photos.values().forEach(first::addAttachment);
        Documents.addTo(first, documents.values());
        conversation.clear();
        messages.setItems(List.of());
        talk.setVisible(true);
        showProposal(List.of());
        ask(first, text.isEmpty() ? null : text);
    }

    /** A reply of the user to the proposal. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "reply", type = String.class)})
    private void say(String text) {
        String reply = text == null ? "" : text.strip();
        if (reply.isEmpty() || working || conversation.isEmpty()) {
            return;
        }
        ask(LLMChatMessage.of(LLMRole.USER, reply), reply);
    }

    /** The model to ask, {@code null} (and the user told why) when there is none or it does not take the photos. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = AI.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "e", type = Exception.class)})
    private AI usableModel() {
        try {
            AI ai = assistantService.model(day == null ? AssistantTask.FOOD_LABELS : AssistantTask.FOOD_LOG);
            if (ai == null) {
                Notification.warning(loc.getValue(NM_L.ERROR_NO_MODEL));
                return null;
            }
            if (needImages(photos, documents) && !ai.isMultimodal()) {
                Notification.warning(loc.getValue(NM_L.ERROR_MODEL_NOT_MULTIMODAL).formatted(ai.getName()));
                return null;
            }
            return ai;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** Sends the message; the model answers on a thread of its own, in the page's request scope. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "message", type = LLMChatMessage.class),
                    @APIParameter(name = "shown", type = String.class)},
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "items", type = List.class),
                    @APILocals(name = "answer", type = MessageListItem.class),
                    @APILocals(name = "history", type = List.class),
                    @APILocals(name = "before", type = List.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void ask(LLMChatMessage message, String shown) {
        if (working) {
            return;
        }
        try {
            AI ai = usableModel();
            if (ai == null) {
                return;
            }
            conversation.add(message);
            List<MessageListItem> items = new ArrayList<>(messages.getItems());
            if (shown != null) {
                items.add(userItem(shown));
            }
            MessageListItem answer = assistantItem("*" + loc.getValue(NM_L.MSG_PHOTO_WORKING) + "*");
            answer.addClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
            items.add(answer);
            messages.setItems(items);
            JavascriptLibrary.scrollToBottomAfterLayout(messages.getElement());
            List<LLMChatMessage> history = List.copyOf(conversation);
            List<DiaryAssistantService.Proposed> before = proposal;
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            setWorking(true);
            Thread.ofVirtual().name("diary-photo")
                    .start(() -> answer(ai, history, before, message, answer, ui, request));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ai", type = AI.class),
                    @APIParameter(name = "history", type = List.class),
                    @APIParameter(name = "before", type = List.class),
                    @APIParameter(name = "message", type = LLMChatMessage.class),
                    @APIParameter(name = "answer", type = MessageListItem.class),
                    @APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "request", type = RequestAttributes.class)},
            locals = {@APILocals(name = "_", type = ThreadCopyRequestAttributes.InRequestScope.class),
                    @APILocals(name = "progress", type = DiaryAssistantService.Progress.class),
                    @APILocals(name = "result", type = DiaryAssistantService.PhotoAnswer.class),
                    @APILocals(name = "e", type = CancellationException.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "error", type = String.class)})
    private void answer(AI ai, List<LLMChatMessage> history, List<DiaryAssistantService.Proposed> before,
                        LLMChatMessage message, MessageListItem answer, UI ui, RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            DiaryAssistantService.Progress progress = (name, arguments) -> onPage(ui, () -> answer.setText(
                    "*" + loc.getValue(NM_L.MSG_CHAT_LOOKING_UP)
                            .formatted(DiaryAssistantService.describeCall(name, arguments)) + "*"));
            DiaryAssistantService.PhotoAnswer result = day == null
                    ? assistantService.foodsFromPhotos(ai, history, progress, () -> cancelled || ui.isClosing())
                    : assistantService.logFromPhotos(ai, day, history, before, progress,
                    () -> cancelled || ui.isClosing());
            onPage(ui, () -> {
                showCreated(result.created());
                conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, result.text()));
                answer.removeClassNames(NomdCssStyles.DIARY_CHAT_PENDING);
                answer.setText(result.text().isBlank() ? "–" : result.text());
                answer.setTime(Instant.now());
                showProposal(result.proposal());
                JavascriptLibrary.scrollToBottomAfterLayout(messages.getElement());
            });
        } catch (CancellationException e) {
            onPage(ui, () -> takeBack(message, answer, null));
        } catch (Exception e) {
            log.warn("Logging from photos failed", e);
            String error = InferenceErrors.messageOf(loc, e);
            onPage(ui, () -> takeBack(message, answer, loc.getValue(NM_L.ERROR_PHOTO_FAILED).formatted(error)));
        } finally {
            onPage(ui, () -> setWorking(false));
        }
    }

    /** A message without an answer leaves the conversation; the error, if any, shows in its place. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "message", type = LLMChatMessage.class),
                    @APIParameter(name = "answer", type = MessageListItem.class),
                    @APIParameter(name = "error", type = String.class)},
            locals = {@APILocals(name = "items", type = List.class)})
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
        if (conversation.isEmpty()) {
            talk.setVisible(error != null);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "entries", type = List.class)})
    private void showProposal(List<DiaryAssistantService.Proposed> entries) {
        proposal = List.copyOf(entries);
        grid.setItems(proposal);
        double kcal = proposal.stream().mapToDouble(p -> p.value(Nutrient.ENERGY)).sum();
        total.setText(proposal.isEmpty() ? loc.getValue(NM_L.MSG_PROPOSAL_EMPTY)
                : String.format(Locale.ROOT, loc.getValue(NM_L.MSG_PROPOSAL_TOTAL), number(kcal)));
        updateButtons();
    }

    /** Adds the foods the model created in a turn to the list. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "foods", type = List.class)})
    private void showCreated(List<Food> foods) {
        if (foods.isEmpty()) {
            return;
        }
        created.addAll(foods);
        createdGrid.setItems(created);
        createdBox.setVisible(true);
        if (day == null) {
            // the hint "none created" goes
            createdBox.getComponentAt(1).setVisible(false);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "value", type = boolean.class)})
    private void setWorking(boolean value) {
        working = value;
        if (value) {
            cancelled = false;
            status.setText("");
        }
        stop.setVisible(value);
        input.setEnabled(!value);
        grid.getDataProvider().refreshAll();
        updateButtons();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void updateButtons() {
        boolean request = !photos.isEmpty() || !documents.isEmpty() || !description.getValue().isBlank();
        propose.setEnabled(!working);
        propose.setText(loc.getValue(!conversation.isEmpty() ? NM_L.LABEL_PROPOSE_AGAIN
                : day == null ? NM_L.LABEL_FIND_FOODS : NM_L.LABEL_PROPOSE));
        propose.setTooltipText(request ? null : loc.getValue(day == null ? NM_L.MSG_FOOD_PHOTO_HINT : NM_L.MSG_PHOTO_HINT));
        accept.setEnabled(!working && !proposal.isEmpty());
    }

    /** Logs the proposal in the group picked and closes. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "entries", type = List.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void acceptProposal() {
        try {
            List<DiaryEntry> entries = assistantService.logProposal(day, group.getValue() == null
                    || group.getValue().isEmpty() ? null : group.getValue(), proposal);
            Notification.success(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_ENTRIES_ADDED), proposal.size()));
            StockNotices.last(loc, stockService, entries);
            cancelled = true;
            close();
            onSaved.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = MessageListItem.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "fullName", type = String.class),
                    @APILocals(name = "item", type = MessageListItem.class)})
    private MessageListItem userItem(String text) {
        String fullName = currentUser.getFullName();
        MessageListItem item = new MessageListItem(text, Instant.now(),
                fullName == null || fullName.isBlank() ? currentUser.getLogin() : fullName);
        item.setUserColorIndex(USER_COLOR);
        return item;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = MessageListItem.class),
            parameters = {@APIParameter(name = "text", type = String.class)},
            locals = {@APILocals(name = "item", type = MessageListItem.class)})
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

    /** For tests: adds a photo as if uploaded, writes the description and asks for the proposal. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "pictures", type = Map.class),
                    @APIParameter(name = "text", type = String.class)})
    public void proposeForTest(Map<String, byte[]> pictures, String text) {
        pictures.forEach(this::addPhoto);
        description.setValue(text == null ? "" : text);
        start();
    }

    /** For tests: replies to the proposal. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "text", type = String.class)})
    public void replyForTest(String text) {
        say(text);
    }

    /** For tests: the proposal shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<DiaryAssistantService.Proposed> proposalForTest() {
        return proposal;
    }

    /** For tests: the conversation with the model. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<LLMChatMessage> conversationForTest() {
        return conversation;
    }

    /** For tests: the foods the model created. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<Food> createdForTest() {
        return created;
    }

    /** For tests: clicks a created food. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "food", type = Food.class)})
    public void openCreatedForTest(Food food) {
        openCreated(food);
    }

    /** For tests: adds the proposal to the diary. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void acceptForTest() {
        acceptProposal();
    }

    /** For tests: whether the model is answering. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean isWorking() {
        return working;
    }
}
