package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;

import java.util.Date;
import java.util.List;

public interface RecipeChatRepository extends ExtendableRepository<RecipeChat> {

    /** The user's conversation about the recipe with the key, {@code null} when there is none. */
    RecipeChat findByKey(User user, String key) throws Exception;

    /** The user's conversations with the cooking planner, the latest changed first. */
    List<RecipeChat> findPlanners(User user) throws Exception;

    /** Moves the photos of all users' conversations that were last changed before the time to the trash; returns how many. */
    int trashPhotos(Date before) throws Exception;
}
