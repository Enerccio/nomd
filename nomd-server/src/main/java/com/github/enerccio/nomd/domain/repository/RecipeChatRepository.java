package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;

public interface RecipeChatRepository extends ExtendableRepository<RecipeChat> {

    /** The user's conversation about the recipe with the key, {@code null} when there is none. */
    RecipeChat findByKey(User user, String key) throws Exception;
}
