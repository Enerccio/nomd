package com.github.enerccio.nomd.domain.collections;

/**
 * How a diary entry found its food: picked by hand, scanned, matched by an alias the user confirmed before, found by
 * search, proposed by the language model, or taken over from an import.
 */
public enum MatchMethod {
    MANUAL,
    BARCODE,
    ALIAS,
    SEARCH,
    LLM,
    IMPORT,
}
