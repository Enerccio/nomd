package com.github.enerccio.nomd.ui.components.food;

import com.vaadin.flow.component.html.Span;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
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
import com.vaadin.flow.component.dialog.Dialog;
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
import java.util.ArrayList;
import java.util.List;

/**
 * A food's photos on its page: the main one shown, all of them in a strip below (a click shows them large); for the
 * user's own food photos are added (uploaded or pasted, scaled as the photo dialogs scale them: its label, the
 * ingredients) and taken away. The changes are kept until the food is saved ({@link #isChanged()},
 * {@link #apply(Food)}).
 */
@Configurable(preConstruction = true)
public class FoodPhoto extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private OffPhotoService offPhotos;

    /** A photo shown: a saved one (its resource) or one added and not saved (its bytes). */
    private record Shown(Resource resource, String name, byte[] data) {
    }

    private final boolean editable;
    private final Div picture = new Div();
    private final Div strip = new Div();
    private final Upload upload = new Upload();
    private final List<Shown> photos = new ArrayList<>();
    private final List<String> removed = new ArrayList<>();
    /** Open Food Facts' photos of the product, shown while the food has none of its own; {@code null} without any. */
    private ReferenceStore.Photos off;
    private final Span credit = new Span();
    private Runnable onChange = () -> { };
    private String foodName = "";

    public FoodPhoto(boolean editable) {
        this.editable = editable;
        addClassName(NomdCssStyles.FOOD_PHOTO);
        picture.addClassName(NomdCssStyles.FOOD_PHOTO_PICTURE);
        strip.addClassName(NomdCssStyles.FOOD_PHOTO_STRIP);
        credit.addClassName(NomdCssStyles.OFF_PHOTO_CREDIT);
        credit.setText(loc.getValue(NM_L.MSG_OFF_PHOTO_CREDIT));
        add(picture, strip, credit);
        if (editable) {
            upload.setUploadHandler(new InMemoryUploadHandler((metadata, data) -> pick(metadata.fileName(), data)));
            upload.setMaxFiles(10);
            upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
            upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS), VaadinIcon.CAMERA.create()));
            upload.setDropAllowed(false);
            upload.addClassName(NomdCssStyles.FOOD_PHOTO_UPLOAD);
            Div buttons = new Div(upload);
            buttons.addClassName(NomdCssStyles.FOOD_PHOTO_BUTTONS);
            add(buttons);
        }
    }

    /**
     * Lets the user paste a picture (Ctrl+V) anywhere in the component, such as the food's page: it is added as a
     * picked one is. Nothing happens for photos that cannot be changed.
     */
    public void pasteInto(Component area) {
        if (editable) {
            JavascriptLibrary.forwardPastedImages(area.getElement(), upload.getElement(), true);
        }
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Shows the food's photos as saved; the changes not saved are dropped. */
    public void show(Food food) {
        photos.clear();
        removed.clear();
        upload.clearFileList();
        foodName = food == null || food.getName() == null ? "" : food.getName();
        try {
            if (food != null && food.getId() != null) {
                for (Resource resource : foodService.photos(food)) {
                    photos.add(new Shown(resource, resource.getOriginalName(), null));
                }
            }
        } catch (Exception e) {
            photos.clear();
        }
        off = offPhotos.find(food);
        refresh();
    }

    /** Whether photos were added or taken away since {@link #show}. */
    public boolean isChanged() {
        return !removed.isEmpty() || photos.stream().anyMatch(photo -> photo.resource() == null);
    }

    /** Saves the changes into the food: the photos taken away go, the added ones come after the others. */
    public Food apply(Food food) throws Exception {
        for (String uuid : removed) {
            food = foodService.removePhoto(food, uuid);
        }
        for (Shown photo : photos) {
            if (photo.resource() == null) {
                food = foodService.addPhoto(food, photo.name(), photo.data());
            }
        }
        return food;
    }

    /** How many photos are shown (saved and added). */
    public int countForTest() {
        return photos.size();
    }

    /** For tests: picks a photo as if uploaded. */
    public void pickForTest(String name, byte[] data) {
        pick(name, data);
    }

    /** For tests: takes the main photo away as its button does. */
    public void removeForTest() {
        if (!photos.isEmpty()) {
            remove(photos.getFirst());
        }
    }

    private void pick(String fileName, byte[] data) {
        byte[] scaled;
        try {
            scaled = PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE);
        } catch (IOException e) {
            Notification.error(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(fileName));
            return;
        }
        photos.add(new Shown(null, fileName, scaled));
        refresh();
        onChange.run();
    }

    private void remove(Shown photo) {
        photos.remove(photo);
        if (photo.resource() != null) {
            removed.add(photo.resource().getUuid());
        }
        refresh();
        onChange.run();
    }

    private void refresh() {
        picture.removeAll();
        strip.removeAll();
        if (!photos.isEmpty()) {
            Image main = image(photos.getFirst());
            main.getElement().addEventListener("click", e -> showLarge());
            picture.add(main);
        }
        // the strip when there is more than the main one to see or to take away
        if (photos.size() > 1 || editable) {
            for (Shown photo : photos) {
                Image thumbnail = image(photo);
                thumbnail.addClassName(NomdCssStyles.FOOD_PHOTO_THUMBNAIL);
                thumbnail.getElement().addEventListener("click", e -> showLarge());
                Div item = new Div(thumbnail);
                item.addClassName(NomdCssStyles.FOOD_PHOTO_ITEM);
                if (editable) {
                    Button remove = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> remove(photo));
                    remove.addThemeVariants(ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL,
                            ButtonVariant.LUMO_ERROR);
                    remove.addClassName(NomdCssStyles.FOOD_PHOTO_REMOVE);
                    remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
                    remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
                    item.add(remove);
                }
                strip.add(item);
            }
        }
        boolean theirs = photos.isEmpty() && off != null;
        if (theirs) {
            Image main = OffPhotos.image(offPhotos, off.photo(), OffPhotoCache.Size.FULL, foodName);
            main.getElement().addEventListener("click", e -> showLarge());
            picture.add(main);
            if (off.labelPhoto() != null) {
                Image label = OffPhotos.image(offPhotos, off.labelPhoto(), OffPhotoCache.Size.THUMBNAIL,
                        loc.getValue(NM_L.LABEL_NUTRITION_LABEL));
                label.addClassName(NomdCssStyles.FOOD_PHOTO_THUMBNAIL);
                label.getElement().addEventListener("click", e -> showLarge());
                strip.add(label);
            }
        }
        picture.setVisible(!photos.isEmpty() || theirs);
        strip.setVisible(photos.size() > 1 || editable && !photos.isEmpty() || theirs && off.labelPhoto() != null);
        credit.setVisible(theirs);
        setVisible(editable || !photos.isEmpty() || theirs);
    }

    /** All the photos large, in a dialog, the main one first. */
    private void showLarge() {
        Div all = new Div();
        all.addClassName(NomdCssStyles.KITCHENWARE_PHOTOS_LARGE);
        for (Shown photo : photos) {
            Image image = image(photo);
            image.addClassName(NomdCssStyles.KITCHENWARE_PHOTO_LARGE);
            all.add(image);
        }
        if (photos.isEmpty() && off != null) {
            for (String path : new String[]{off.photo(), off.labelPhoto()}) {
                if (path != null) {
                    Image image = OffPhotos.image(offPhotos, path, OffPhotoCache.Size.FULL, foodName);
                    image.addClassName(NomdCssStyles.KITCHENWARE_PHOTO_LARGE);
                    all.add(image);
                }
            }
        }
        Dialog dialog = new Dialog(all);
        dialog.setHeaderTitle(foodName);
        dialog.getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> dialog.close()));
        dialog.open();
    }

    private Image image(Shown photo) {
        if (photo.resource() == null) {
            byte[] data = photo.data();
            StreamResource stream = new StreamResource("photo.jpg", () -> new ByteArrayInputStream(data));
            stream.setContentType("image/jpeg");
            return new Image(stream, photo.name() == null ? foodName : photo.name());
        }
        return image(resourceService, photo.resource(), foodName);
    }

    /** A saved photo's resource as an image. */
    private static Image image(ResourceService resourceService, Resource resource, String alt) {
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
        return new Image(stream, alt);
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
