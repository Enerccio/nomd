package com.github.enerccio.nomd.ui.components;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.server.StreamResource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;

/** The photos of a piece of kitchenware: the main one as an image and as a small picture, and all of them large in a dialog. */
@Configurable(preConstruction = true)
public class CookwarePhotos {

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private Localization loc;

    /** The piece's main photo, {@code null} without one. */
    public Image image(Cookware piece) {
        try {
            Resource resource = piece == null || piece.getId() == null ? null : cookwareService.photo(piece);
            return resource == null ? null : image(resource, piece.getName());
        } catch (Exception e) {
            return null;
        }
    }

    /** A photo's resource as an image. */
    public Image image(Resource resource, String alt) {
        StreamResource stream = new StreamResource(resource.getUuid() + "." + resource.getMimeType()
                .substring(resource.getMimeType().indexOf('/') + 1), () -> {
            try {
                return new ByteArrayInputStream(resourceService.getResourceData(resource));
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        });
        stream.setContentType(resource.getMimeType());
        return new Image(stream, alt);
    }

    /**
     * A small picture of the piece (an empty span without a photo); with {@code zoom} a click shows it large (and does
     * not reach what the picture is in).
     */
    public Component thumbnail(Cookware piece, boolean zoom) {
        Image image = image(piece);
        if (image == null) {
            return new Span();
        }
        image.addClassName(NomdCssStyles.KITCHENWARE_THUMBNAIL);
        if (zoom) {
            image.addClassName(NomdCssStyles.KITCHENWARE_THUMBNAIL_ZOOM);
            image.getElement().setAttribute("title", piece.getName());
            image.getElement().addEventListener("click", e -> showLarge(piece)).stopPropagation();
        }
        return image;
    }

    /** The piece's photos large, in a dialog, the main one first. */
    public void showLarge(Cookware piece) {
        java.util.List<Resource> resources;
        try {
            resources = piece == null || piece.getId() == null ? java.util.List.of() : cookwareService.photos(piece);
        } catch (Exception e) {
            return;
        }
        if (resources.isEmpty()) {
            return;
        }
        com.vaadin.flow.component.html.Div all = new com.vaadin.flow.component.html.Div();
        all.addClassName(NomdCssStyles.KITCHENWARE_PHOTOS_LARGE);
        for (Resource resource : resources) {
            Image image = image(resource, piece.getName());
            image.addClassName(NomdCssStyles.KITCHENWARE_PHOTO_LARGE);
            all.add(image);
        }
        Dialog dialog = new Dialog(all);
        dialog.setHeaderTitle(piece.getName());
        dialog.getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> dialog.close()));
        dialog.open();
    }
}
