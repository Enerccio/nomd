package com.github.enerccio.nomd.domain.collections;

/** How far the language model is with the photos of an unknown product. */
public enum ProductReading {

    /** Photos are there, nothing has read them yet. */
    WAITING,
    RUNNING,
    /** Read: a food to confirm. */
    DRAFT,
    /** Nothing could be read, or the model failed. */
    FAILED;
}
