package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.server.StreamResource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;

/** The photos of an unknown product, small; a click shows one large. */
@Configurable(preConstruction = true)
public class StockPhotos extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private StockScanService scanService;

    public StockPhotos(StockItem item) {
        addClassName(NomdCssStyles.KITCHENWARE_PHOTO);
        for (ProductPhoto kind : ProductPhoto.values()) {
            byte[] photo = null;
            try {
                photo = item.getPhoto(kind) == null ? null : scanService.photo(item, kind);
            } catch (Exception e) {
                // shown without it
            }
            if (photo != null) {
                byte[] data = photo;
                Image image = image(data, kind);
                image.addClassName(NomdCssStyles.KITCHENWARE_THUMBNAIL);
                image.addClickListener(e -> {
                    Dialog large = new Dialog(loc.getValue(kind.getLabel()));
                    Image full = image(data, kind);
                    full.addClassName(NomdCssStyles.KITCHENWARE_PHOTO_LARGE);
                    large.add(full);
                    large.open();
                });
                add(image);
            }
        }
        setVisible(getComponentCount() > 0);
    }

    private Image image(byte[] data, ProductPhoto kind) {
        StreamResource stream = new StreamResource("photo.jpg", () -> new ByteArrayInputStream(data));
        stream.setContentType("image/jpeg");
        return new Image(stream, loc.getValue(kind.getLabel()));
    }
}
