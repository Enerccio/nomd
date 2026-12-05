package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * A food's photo on its page: shown, and for the user's own food changed (a photo uploaded, scaled as the photo
 * dialogs scale them) or removed. The change is kept until the food is saved ({@link #isChanged()},
 * {@link #getPhoto()}).
 */
@Configurable(preConstruction = true)
public class FoodPhoto extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private ResourceService resourceService;

    private final boolean editable;
    private final Div picture = new Div();
    private final Upload upload = new Upload();
    private final Button remove = new Button();
    private Runnable onChange = () -> { };
    private boolean hadPhoto;
    private boolean changed;
    private String photoName;
    private byte[] photo;

    public FoodPhoto(boolean editable) {
        this.editable = editable;
        addClassName(NomdCssStyles.FOOD_PHOTO);
        picture.addClassName(NomdCssStyles.FOOD_PHOTO_PICTURE);
        add(picture);
        if (editable) {
            upload.setUploadHandler(new InMemoryUploadHandler((metadata, data) -> pick(metadata.fileName(), data)));
            upload.setMaxFiles(1);
            upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
            upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_PHOTO), VaadinIcon.CAMERA.create()));
            upload.setDropAllowed(false);
            upload.addClassName(NomdCssStyles.FOOD_PHOTO_UPLOAD);
            remove.setIcon(VaadinIcon.TRASH.create());
            remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
            remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
            remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
            remove.addClickListener(e -> removePhoto());
            Div buttons = new Div(upload, remove);
            buttons.addClassName(NomdCssStyles.FOOD_PHOTO_BUTTONS);
            add(buttons);
        }
    }

    /**
     * Lets the user paste a picture (Ctrl+V) anywhere in the component, such as the food's page: it replaces the photo
     * as a picked one does. Nothing happens for a photo that cannot be changed.
     */
    public void pasteInto(Component area) {
        if (editable) {
            JavascriptLibrary.forwardPastedImages(area.getElement(), upload.getElement(), true);
        }
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Shows the food's photo as saved; a change not saved is dropped. */
    public void show(Food food) {
        changed = false;
        photoName = null;
        photo = null;
        upload.clearFileList();
        Image image = image(foodService, resourceService, food);
        hadPhoto = image != null;
        picture.removeAll();
        if (image != null) {
            picture.add(image);
        }
        refresh();
    }

    /** Whether the photo was changed or removed since {@link #show}. */
    public boolean isChanged() {
        return changed;
    }

    /** The photo picked, {@code null} when it was removed. */
    public byte[] getPhoto() {
        return photo;
    }

    public String getPhotoName() {
        return photoName;
    }

    /** For tests: picks a photo as if uploaded. */
    public void pickForTest(String name, byte[] data) {
        pick(name, data);
    }

    /** For tests: removes the photo as the bin does. */
    public void removeForTest() {
        removePhoto();
    }

    private void pick(String fileName, byte[] data) {
        byte[] scaled;
        try {
            scaled = PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE);
        } catch (IOException e) {
            Notification.error(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(fileName));
            return;
        }
        photo = scaled;
        photoName = fileName;
        changed = true;
        StreamResource stream = new StreamResource("photo.jpg", () -> new ByteArrayInputStream(scaled));
        stream.setContentType("image/jpeg");
        picture.removeAll();
        picture.add(new Image(stream, fileName));
        refresh();
        onChange.run();
    }

    private void removePhoto() {
        photo = null;
        photoName = null;
        changed = hadPhoto;
        upload.clearFileList();
        picture.removeAll();
        refresh();
        onChange.run();
    }

    private void refresh() {
        boolean shown = picture.getChildren().findAny().isPresent();
        picture.setVisible(shown);
        remove.setVisible(shown);
        setVisible(editable || shown);
    }

    /** The food's photo as an image, {@code null} without one. */
    public static Image image(FoodService foodService, ResourceService resourceService, Food food) {
        try {
            Resource resource = food == null || food.getId() == null ? null : foodService.photo(food);
            if (resource == null) {
                return null;
            }
            String type = resource.getMimeType() == null ? "image/jpeg" : resource.getMimeType();
            StreamResource stream = new StreamResource(resource.getUuid() + "." + type.substring(type.indexOf('/') + 1),
                    () -> {
                        try {
                            return new ByteArrayInputStream(resourceService.getResourceData(resource));
                        } catch (Exception ex) {
                            throw new IllegalStateException(ex);
                        }
                    });
            stream.setContentType(type);
            return new Image(stream, food.getName());
        } catch (Exception e) {
            return null;
        }
    }
}
