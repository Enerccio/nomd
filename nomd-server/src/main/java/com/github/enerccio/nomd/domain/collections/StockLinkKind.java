package com.github.enerccio.nomd.domain.collections;

/** What a {@code StockLink} says about a food. The names are stored: never rename one. */
public enum StockLinkKind {

    /** The food a shop's receipt text means. */
    RECEIPT,
    /** A food at home that stands for the food of a recipe: the link's text is the uuid of the recipe's food. */
    STANDS_FOR;
}
