package com.github.enerccio.nomd.domain.service;

import java.util.List;

/**
 * Imports the custom foods and recipes read from Cronometer's web app as the current user's foods and recipes
 * (source {@code cronometer}, values as Cronometer gave them). Importing a file again updates what it imported before.
 * Import the foods file before the recipes file: recipes find their custom ingredients by name.
 * <p>
 * Ingredients from Cronometer's own databases (NCCDB, USDA...) become the user's foods with the source
 * {@code cronometer-<database>} and only the energy their recipe line implies, to be matched to a real database later.
 */
public interface CronometerImportService {

    /**
     * @param foods        custom foods imported
     * @param recipes      recipes imported
     * @param placeholders foods made for ingredients from Cronometer's databases
     * @param warnings     what was left out and why (values with an unknown basis, unknown nutrients...)
     */
    record Result(int foods, int recipes, int placeholders, List<String> warnings) {
    }

    /**
     * Imports one file (custom foods or recipes).
     *
     * @throws IllegalArgumentException when the text is not such a file
     */
    Result importFile(String json) throws Exception;

}
