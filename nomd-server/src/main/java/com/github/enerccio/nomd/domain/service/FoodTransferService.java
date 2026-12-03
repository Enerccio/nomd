package com.github.enerccio.nomd.domain.service;

import java.util.List;

/**
 * The current user's foods, supplements and recipes in nomd's own file ({@code FoodsFile.schema.json}): export
 * writes all of them; import creates or updates them. An imported food is found again by its source and source id,
 * else by its id as the uuid of one of the user's foods; otherwise it is new. Ingredients are foods of the file or
 * foods on the server (usually shared database foods) by source and source id.
 */
public interface FoodTransferService {

    /**
     * @param created  foods made
     * @param updated  foods that were there and were updated
     * @param warnings what was left out and why (unknown nutrients, ingredients not found...)
     */
    record Result(int created, int updated, List<String> warnings) {
    }

    /** The user's foods (not deleted) as a file, as JSON. */
    String exportFoods() throws Exception;

    /**
     * Imports a file.
     *
     * @throws IllegalArgumentException when the text is not such a file (or a version this nomd does not read)
     */
    Result importFoods(String json) throws Exception;
}
