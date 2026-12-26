package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;

import java.time.LocalDate;
import java.util.List;

public interface PlannedRecipeRepository extends ExtendableRepository<PlannedRecipe> {

    /** The user's recipes still to be cooked, by day, those without one last. */
    List<PlannedRecipe> findOpen(User user) throws Exception;

    /** The user's planned recipes of the days, cooked ones too. */
    List<PlannedRecipe> findByDays(User user, LocalDate from, LocalDate to) throws Exception;

    /** The user's plans of the recipe, cooked ones too. */
    List<PlannedRecipe> findByRecipe(User user, Food recipe) throws Exception;

    /** The user's plan sent with the phone's key, a cancelled one too, {@code null} for none. */
    PlannedRecipe findByKey(User user, String key) throws Exception;

    /** Whether a plan of any user has the uuid, one in the trash too. */
    boolean isTaken(String uuid) throws Exception;
}
