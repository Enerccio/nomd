package com.github.enerccio.nomd.domain.service;

import java.util.List;

/**
 * The current user's data in nomd's own file ({@code NomdFile.schema.json}): foods, recipes and supplements, the
 * diary, biometrics, exercise and nutrient targets. Export writes all of it; import changes only what the file has.
 * An imported food is found again by its source and source id, else by its id as the uuid of one of the user's foods;
 * otherwise it is new. A diary day of the file replaces that day's entries, and so do the exercise days; a biometric
 * is updated when one of the same metric, time and origin is there; a target replaces the nutrient's target. Diary
 * entries and ingredients refer to foods of the file or to foods on the server (usually shared database foods) by
 * source and source id.
 */
public interface DataTransferService {

    /**
     * @param created    foods made
     * @param updated    foods that were there and were updated
     * @param days       diary days written
     * @param entries    diary entries written
     * @param biometrics biometrics written (new or updated)
     * @param exercises  exercises written
     * @param targets    targets set
     * @param warnings   what was left out and why (unknown nutrients, foods not found...)
     */
    record Result(int created, int updated, int days, int entries, int biometrics, int exercises, int targets,
                  List<String> warnings) {
    }

    /** All of the user's data (nothing deleted) as a file, as JSON. */
    String exportData() throws Exception;

    /**
     * Imports a file.
     *
     * @throws IllegalArgumentException when the text is not such a file (or a version this nomd does not read)
     */
    Result importData(String json) throws Exception;
}
