package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Language;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.label.LabelStyle;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OffSendService;
import com.github.enerccio.nomd.domain.service.OffSendService.Photo;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Sends a food's product to Open Food Facts: what they have beside what would go, the texts and values they lack picked
 * at first, the photos only once the user says what each shows. Nothing goes before the user confirms that it is from the
 * package and may be public.
 */
@Configurable(preConstruction = true)
public class OffSendDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(OffSendDialog.class);

    /** The smallest photo they take. */
    private static final int MIN_WIDTH = 640;
    private static final int MIN_HEIGHT = 160;

    @Autowired
    private Localization loc;

    @Autowired
    private OffSendService sendService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private SettingService settingService;

    private final Food food;
    private final Div status = new Div();
    private final Div form = new Div();
    private final Select<Language> language = new Select<>();
    private final TextField name = new TextField();
    private final TextField brand = new TextField();
    private final TextField quantity = new TextField();
    private final Map<Nutrient, Checkbox> values = new EnumMap<>(Nutrient.class);
    private final Div photoList = new Div();
    private final Map<Select<Photo>, byte[]> photos = new java.util.LinkedHashMap<>();
    private final Checkbox confirm = new Checkbox();
    private final Button send = new Button();
    private boolean withoutFiber;
    private OffSendService.Product theirs;
    private volatile boolean working;

    public OffSendDialog(Food food) {
        this.food = food;
        // the button's text without its "…"
        setHeaderTitle(loc.getValue(NM_L.LABEL_SEND_TO_OFF).replaceAll("\\s*…$", ""));
        addClassNames(NomdCssStyles.DIARY_DIALOG, NomdCssStyles.OFF_SEND);
        status.addClassName(NomdCssStyles.DASHBOARD_HINT);
        form.setVisible(false);
        add(status, form);
        send.setText(loc.getValue(NM_L.LABEL_SEND));
        send.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        send.setEnabled(false);
        send.addClickListener(e -> send());
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), send);
        status.setText(loc.getValue(NM_L.MSG_OFF_SEND_ASKING));
        inBackground("off-ask", () -> {
            OffSendService.Product product = sendService.ask(food);
            return () -> show(product);
        });
    }

    // --- what would go ---

    private void show(OffSendService.Product product) {
        theirs = product;
        String code = sendService.barcode(food);
        status.setText(loc.getValue(product == null ? NM_L.MSG_OFF_SEND_NEW : NM_L.MSG_OFF_SEND_KNOWN).formatted(code));
        try {
            withoutFiber = settingService.getOrCreate(UserSetting.class).getLabelTemplate().style() != LabelStyle.USA;
            language.setLabel(loc.getValue(NM_L.LABEL_PACKAGE_LANGUAGE));
            language.setItemLabelGenerator(loc::getDisplayName);
            language.setItems(loc.getAvailableLanguages());
            language.setValue(loc.getCurrentLanguage());
            // a product of theirs brings nothing of its own but photos
            boolean own = !food.isShared() && !food.isTransient();
            text(name, L.LABEL_NAME, own ? food.getName() : null, product == null ? null : product.name());
            text(brand, NM_L.LABEL_BRAND, own ? food.getBrand() : null, product == null ? null : product.brand());
            text(quantity, NM_L.LABEL_PACKAGE_SIZE, own ? packageSize() : null,
                    product == null ? null : product.quantity());
            Div texts = new Div(language, name, brand, quantity);
            texts.addClassName(NomdCssStyles.OFF_SEND_TEXTS);
            form.add(texts, own ? valueTable(product) : new Div(), photoPart());
            confirm.setLabel(loc.getValue(NM_L.LABEL_OFF_CONFIRM));
            confirm.addValueChangeListener(e -> update());
            form.add(confirm);
            form.setVisible(true);
            update();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            close();
        }
    }

    /** A text: filled in when they lack it, else empty (nothing is sent) with what they have below. */
    private void text(TextField field, Object label, String ours, String known) {
        field.setLabel(label instanceof L l ? loc.getValue(l) : loc.getValue((NM_L) label));
        field.setClearButtonVisible(true);
        field.setMaxLength(200);
        field.setValueChangeMode(ValueChangeMode.LAZY);
        if (known == null) {
            field.setValue(ours == null ? "" : ours);
        } else {
            field.setHelperText(loc.getValue(NM_L.MSG_OFF_THEY_HAVE).formatted(known));
            field.setPlaceholder(loc.getValue(NM_L.LABEL_NOT_SENT));
        }
        field.addValueChangeListener(e -> update());
    }

    /** The weight of the food's portion that is a package. */
    private String packageSize() {
        for (Portion portion : food.getPortions()) {
            if ("package".equals(portion.key()) && portion.grams() != null) {
                return NutrientFormat.format(portion.grams(), loc.getLocale()) + " g";
            }
        }
        return null;
    }

    private Div valueTable(OffSendService.Product product) throws Exception {
        Map<Nutrient, Double> ours = sendService.values(food, withoutFiber);
        if (ours.isEmpty() || product != null && product.perServing()) {
            Div none = new Div(loc.getValue(ours.isEmpty() ? NM_L.MSG_OFF_NO_VALUES : NM_L.MSG_OFF_PER_SERVING));
            none.addClassName(NomdCssStyles.DASHBOARD_HINT);
            return none;
        }
        Div table = new Div(new Span(loc.getValue(NM_L.LABEL_PER_100_G)), new Span(loc.getValue(NM_L.LABEL_YOUR_VALUE)),
                new Span(loc.getValue(NM_L.LABEL_OFF_HAS_VALUE)));
        table.addClassName(NomdCssStyles.OFF_SEND_VALUES);
        ours.forEach((nutrient, amount) -> {
            Double known = product == null ? null : product.values().get(nutrient);
            Checkbox pick = new Checkbox(loc.getValue(nutrient.getLabel()), known == null);
            pick.addValueChangeListener(e -> update());
            values.put(nutrient, pick);
            table.add(pick, new Span(amount(nutrient, amount)), new Span(known == null ? "–" : amount(nutrient, known)));
        });
        return table;
    }

    private String amount(Nutrient nutrient, double amount) {
        return NutrientFormat.format(amount, nutrient.getUnit().getSymbol(), loc.getLocale());
    }

    // --- photos ---

    private Div photoPart() throws Exception {
        Div hint = new Div(loc.getValue(NM_L.MSG_OFF_PHOTOS_SEND_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        photoList.addClassName(NomdCssStyles.OFF_SEND_PHOTOS);
        if (food.getId() != null && !food.isShared()) {
            for (Resource photo : foodService.photos(food)) {
                addPhoto(photo.getOriginalName(), resourceService.getResourceData(photo), false);
            }
        }
        Upload upload = new Upload();
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS), VaadinIcon.CAMERA.create()));
        upload.setDropAllowed(false);
        upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        upload.setUploadHandler(new InMemoryUploadHandler((metadata, data) -> {
            addPhoto(metadata.fileName(), data, true);
            upload.clearFileList();
        }));
        return new Div(hint, photoList, upload);
    }

    /** A photo to send, written anew (upright, without the place and time a phone keeps in it); a saved one too small is left out. */
    private void addPhoto(String fileName, byte[] data, boolean picked) {
        byte[] scaled;
        try {
            scaled = PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE);
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(scaled));
            if (image.getWidth() < MIN_WIDTH || image.getHeight() < MIN_HEIGHT) {
                if (picked) {
                    Notification.error(loc.getValue(NM_L.ERROR_PHOTO_TOO_SMALL).formatted(fileName));
                }
                return;
            }
        } catch (IOException e) {
            if (picked) {
                Notification.error(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(fileName));
            }
            return;
        }
        Image image = new Image(DownloadHandler.fromInputStream(event -> new DownloadResponse(
                new ByteArrayInputStream(scaled), "photo.jpg", "image/jpeg", scaled.length)), fileName);
        Select<Photo> shows = new Select<>();
        shows.setAriaLabel(fileName);
        shows.setItems(Photo.values());
        shows.setEmptySelectionAllowed(true);
        shows.setEmptySelectionCaption(loc.getValue(NM_L.LABEL_NOT_SENT));
        shows.setItemLabelGenerator(photo -> photo == null ? loc.getValue(NM_L.LABEL_NOT_SENT) : label(photo));
        shows.addValueChangeListener(e -> {
            // one photo for each side: the last picked stands
            if (e.getValue() != null) {
                photos.keySet().stream().filter(other -> other != shows && other.getValue() == e.getValue())
                        .forEach(other -> other.setValue(null));
            }
            update();
        });
        photos.put(shows, scaled);
        photoList.add(new Div(image, shows));
    }

    private String label(Photo photo) {
        String label = loc.getValue(switch (photo) {
            case FRONT -> NM_L.ENUM_PRODUCT_PHOTO_FRONT;
            case NUTRITION -> NM_L.ENUM_PRODUCT_PHOTO_LABEL;
            case INGREDIENTS -> NM_L.LABEL_INGREDIENTS;
        });
        return theirs != null && theirs.photos().contains(photo)
                ? label + " (" + loc.getValue(NM_L.LABEL_OFF_HAS_VALUE) + " ✓)" : label;
    }

    // --- sending ---

    private OffSendService.Shipment shipment() {
        Set<Nutrient> picked = EnumSet.noneOf(Nutrient.class);
        values.forEach((nutrient, pick) -> {
            if (pick.getValue()) {
                picked.add(nutrient);
            }
        });
        Map<Photo, byte[]> pictures = new EnumMap<>(Photo.class);
        photos.forEach((shows, data) -> {
            if (shows.getValue() != null) {
                pictures.put(shows.getValue(), data);
            }
        });
        return new OffSendService.Shipment(theirs == null, language.getValue().code(), name.getValue().strip(),
                brand.getValue().strip(), quantity.getValue().strip(), picked, withoutFiber, pictures);
    }

    /** Something to send, a name for a product they do not have, and the user's confirmation. */
    private void update() {
        boolean something = !name.isEmpty() || !brand.isEmpty() || !quantity.isEmpty()
                || values.values().stream().anyMatch(Checkbox::getValue)
                || photos.keySet().stream().anyMatch(shows -> shows.getValue() != null);
        send.setEnabled(!working && confirm.getValue() && something && language.getValue() != null
                && (theirs != null || !name.getValue().isBlank()));
    }

    private void send() {
        if (working || !confirm.getValue()) {
            return;
        }
        OffSendService.Shipment shipment = shipment();
        working = true;
        form.setEnabled(false);
        update();
        status.setText(loc.getValue(NM_L.MSG_OFF_SENDING));
        inBackground("off-send", () -> {
            Map<Photo, String> refused = sendService.send(food, shipment);
            return () -> sent(refused);
        });
    }

    private void sent(Map<Photo, String> refused) {
        working = false;
        Anchor page = new Anchor(sendService.page(food), sendService.page(food), AnchorTarget.BLANK);
        page.getElement().setAttribute("rel", "noopener noreferrer");
        status.removeAll();
        status.add(new Div(loc.getValue(NM_L.MSG_OFF_SENT)), page);
        if (!refused.isEmpty()) {
            status.add(new Div(loc.getValue(NM_L.MSG_OFF_PHOTOS_REFUSED).formatted(refused.entrySet().stream()
                    .map(photo -> label(photo.getKey()) + " (" + photo.getValue() + ")")
                    .collect(Collectors.joining(", ")))));
        }
        form.setVisible(false);
        getFooter().removeAll();
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
    }

    private void failed(Exception e) {
        working = false;
        form.setEnabled(true);
        String message = e instanceof OffSendService.RefusedException refused && refused.isLogin()
                ? loc.getValue(NM_L.ERROR_OFF_LOGIN)
                : loc.getValue(NM_L.ERROR_OFF_SEND).formatted(Objects.requireNonNullElse(e.getMessage(),
                        e.getClass().getSimpleName()));
        status.setText(message);
        update();
    }

    private interface Work {
        /** @return what to do on the page then */
        Runnable run() throws Exception;
    }

    /** Asks them on a thread of its own, in the page's request scope. */
    private void inBackground(String threadName, Work work) {
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        Thread.ofVirtual().name(threadName).start(() -> {
            try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                onPage(ui, work.run());
            } catch (Exception e) {
                log.warn("Open Food Facts: {}", e.toString());
                onPage(ui, () -> failed(e));
            }
        });
    }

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

    // --- tests ---

    /** For tests: whether what they have is shown (or could not be asked for). */
    public boolean isWaitingForTest() {
        return working || !form.isVisible() && status.getText().equals(loc.getValue(NM_L.MSG_OFF_SEND_ASKING));
    }

    public String statusForTest() {
        return status.getElement().getTextRecursively();
    }

    public List<Nutrient> pickedForTest() {
        return new ArrayList<>(shipment().values());
    }

    /** For tests: says what the photo shows, by its place in the list. */
    public void showsForTest(int index, Photo photo) {
        new ArrayList<>(photos.keySet()).get(index).setValue(photo);
    }

    public int photosForTest() {
        return photos.size();
    }

    public void addPhotoForTest(String name, byte[] data) {
        addPhoto(name, data, true);
    }

    public boolean canSendForTest() {
        return send.isEnabled();
    }

    public void confirmForTest() {
        confirm.setValue(true);
    }

    public void sendForTest() {
        send.click();
    }
}
