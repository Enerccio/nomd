package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;

import java.util.List;

public interface FoodShareRepository extends ExtendableRepository<FoodShare> {

    /** The offers to the user they have not answered, of users that still exist, the newest first. */
    List<FoodShare> findPending(User recipient) throws Exception;

    /** How many offers {@link #findPending} finds. */
    long countPending(User recipient) throws Exception;

    /** What the user offered to users that still exist, the newest first, at most {@code limit}. */
    List<FoodShare> findSent(User owner, int limit) throws Exception;

    /** The user's offers of the food, the newest first. */
    List<FoodShare> findSentOf(User owner, String sourceUuid) throws Exception;

    /** The users the user offered something or who offered them something. */
    List<User> findPeople(User user) throws Exception;
}
