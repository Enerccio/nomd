package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/** The photos of a product: a button each for its front, its nutrition table and its date. */
@Configurable(preConstruction = true)
public class PhotoPicks extends Div {

    @Autowired
    private Localization loc;

    private final Map<ProductPhoto, byte[]> photos = new EnumMap<>(ProductPhoto.class);

    public PhotoPicks() {
        addClassName(NomdCssStyles.KITCHENWARE_BUTTONS);
        for (ProductPhoto kind : ProductPhoto.values()) {
            Upload upload = new Upload();
            upload.setMaxFiles(1);
            upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
            upload.setDropAllowed(false);
            upload.setUploadButton(new Button(loc.getValue(kind.getLabel()), VaadinIcon.CAMERA.create()));
            upload.setUploadHandler(new InMemoryUploadHandler((metadata, data) -> pick(kind, metadata.fileName(), data)));
            upload.addFileRemovedListener(e -> photos.remove(kind));
            upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
            add(upload);
        }
    }

    private void pick(ProductPhoto kind, String name, byte[] data) {
        try {
            photos.put(kind, PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE));
        } catch (IOException e) {
            Notification.show(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
        }
    }

    public Map<ProductPhoto, byte[]> getPhotos() {
        return Map.copyOf(photos);
    }

    /** For tests: a photo picked. */
    void pickForTest(ProductPhoto kind, byte[] data) {
        pick(kind, "photo.png", data);
    }
}
