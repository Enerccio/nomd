package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.function.SerializableFunction;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;

import java.io.ByteArrayInputStream;

/**
 * Open Food Facts' photos in the pages: the browser asks for each when it shows it, and the server fetches it then when
 * it is not kept, without holding up the page.
 */
public final class OffPhotos {

    private OffPhotos() {
    }

    /** A photo of a path of {@link OffPhotoService#find}. */
    public static Image image(OffPhotoService photos, String path, OffPhotoCache.Size size, String alt) {
        return new Image(DownloadHandler.fromInputStream(event -> {
            byte[] data = photos.load(path, size);
            return data == null ? DownloadResponse.error(404)
                    : new DownloadResponse(new ByteArrayInputStream(data), "photo.jpg", "image/jpeg", data.length);
        }), alt);
    }

    /** The food's thumbnail in a list, {@code null} without one. */
    public static Image thumbnail(OffPhotoService photos, Food food) {
        ReferenceStore.Photos found = photos.find(food);
        if (found == null) {
            return null;
        }
        // the name stands beside it
        Image image = image(photos, found.photo(), OffPhotoCache.Size.THUMBNAIL, "");
        image.addClassName(NomdCssStyles.OFF_PHOTO_THUMBNAIL);
        return image;
    }

    /** The foods of a search's list: the thumbnail when there is one, and the label. */
    public static ComponentRenderer<Component, Food> renderer(OffPhotoService photos,
                                                              SerializableFunction<Food, String> label) {
        return new ComponentRenderer<>(food -> {
            Span text = new Span(label.apply(food));
            Image thumbnail = thumbnail(photos, food);
            if (thumbnail == null) {
                return text;
            }
            Div row = new Div(thumbnail, text);
            row.addClassName(NomdCssStyles.OFF_PHOTO_OPTION);
            return row;
        });
    }
}
