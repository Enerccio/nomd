package com.github.enerccio.nomd.domain.importer;

import java.nio.file.Path;

/**
 * Reads one kind of food database download and passes its foods on, one at a time (the files are large).
 */
public interface FoodDatabaseReader {

    /** What a reader passes on while it reads. */
    interface Sink {

        /** A food read. */
        void food(ImportedFood food) throws Exception;

        /** A nutrient of the source the catalog has no place for, as "code name"; counted per food. */
        void unmapped(String nutrient);

        /** Something to look at (a value left out, a food skipped). */
        void warn(String text);

        /** A food that was left out (no id or name). */
        void skipped();
    }

    /**
     * Reads the file.
     *
     * @throws IllegalArgumentException when the file is not such a download
     */
    void read(Path file, Sink sink) throws Exception;
}
