package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.StockLinkKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * What the user confirmed once and nomd remembers: the food a shop means by the text on its receipt, and the size of its
 * package.
 */
@Entity
@Table(name = "stock_links")
public class StockLink extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "food_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Food food;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StockLinkKind kind = StockLinkKind.RECEIPT;

    /** The shop as {@code ShopTexts} compares it, empty when the receipt named none. */
    @Column(nullable = false, length = 64)
    private String shop = "";

    /** The text as {@code ShopTexts} compares it; the uuid of the recipe's food of a food that stands for it. */
    @Column(nullable = false, length = 128)
    private String text = "";

    /** The shop and the text as printed the last time. */
    @ExtendedAttribute
    @Transient
    private String shopName;

    @ExtendedAttribute
    @Transient
    private String printed;

    /** Grams of one package, {@code null} when not known. */
    @ExtendedAttribute
    @Transient
    private Double size;

    public Food getFood() {
        return food;
    }

    public void setFood(Food food) {
        this.food = food;
    }

    public StockLinkKind getKind() {
        return kind;
    }

    public void setKind(StockLinkKind kind) {
        this.kind = kind;
    }

    public String getShop() {
        return shop;
    }

    public void setShop(String shop) {
        this.shop = shop;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getShopName() {
        return shopName;
    }

    public void setShopName(String shopName) {
        this.shopName = shopName;
    }

    public String getPrinted() {
        return printed;
    }

    public void setPrinted(String printed) {
        this.printed = printed;
    }

    public Double getSize() {
        return size;
    }

    public void setSize(Double size) {
        this.size = size;
    }

    /** What the trash calls it. */
    public String getName() {
        return shopName == null ? printed : shopName + ": " + printed;
    }
}
