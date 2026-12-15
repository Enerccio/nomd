package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.llm.commons.domain.traits.Fulltextable;
import jakarta.persistence.*;

/**
 * A piece of the user's cookware (pot, pan, baking tray, lunch box) with its empty weight, so the weight on the scale
 * becomes the weight of the food. Its photos (with the lid and without, say) are resources linked to the piece; the first
 * is its main photo, shown in lists.
 */
@Entity
@Table(name = "cookware")
public class Cookware extends ExtendableEntity {

    @Fulltextable
    @Column(nullable = false)
    private String name;

    /** Grams, without the lid. */
    @ExtendedAttribute
    @Transient
    private Double emptyWeight;

    /** Grams of the lid alone, {@code null} when it has none or it is not weighed apart. */
    @ExtendedAttribute
    @Transient
    private Double lidWeight;

    /** The uuid of the main photo's resource. */
    @ExtendedAttribute
    @Transient
    private String photo;

    /** The uuids of the other photos' resources, comma-separated, in the order they were added. */
    @ExtendedAttribute
    @Transient
    private String morePhotos;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Double getEmptyWeight() {
        return emptyWeight;
    }

    public void setEmptyWeight(Double emptyWeight) {
        this.emptyWeight = emptyWeight;
    }

    public Double getLidWeight() {
        return lidWeight;
    }

    public void setLidWeight(Double lidWeight) {
        this.lidWeight = lidWeight;
    }

    public String getPhoto() {
        return photo;
    }

    public void setPhoto(String photo) {
        this.photo = photo;
    }

    /** The uuids of all the piece's photos, the main one first. */
    public java.util.List<String> getPhotos() {
        java.util.List<String> photos = new java.util.ArrayList<>();
        if (photo != null) {
            photos.add(photo);
        }
        if (morePhotos != null) {
            for (String uuid : morePhotos.split(",")) {
                if (!uuid.isBlank()) {
                    photos.add(uuid.strip());
                }
            }
        }
        return photos;
    }

    /** Sets all the photos: the first is the main one. */
    public void setPhotos(java.util.List<String> photos) {
        this.photo = photos == null || photos.isEmpty() ? null : photos.getFirst();
        this.morePhotos = photos == null || photos.size() < 2 ? null : String.join(",", photos.subList(1, photos.size()));
    }

    /**
     * The weight of the food in this piece.
     *
     * @param gross    what the scale shows with the piece on it
     * @param withLid  whether the lid is on the scale too
     */
    public double netWeight(double gross, boolean withLid) {
        double tare = emptyWeight == null ? 0 : emptyWeight;
        if (withLid && lidWeight != null) {
            tare += lidWeight;
        }
        return gross - tare;
    }
}
