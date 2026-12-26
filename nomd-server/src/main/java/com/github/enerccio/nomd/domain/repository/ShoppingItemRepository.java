package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.ShoppingItemStatus;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;

import java.util.Collection;
import java.util.List;

public interface ShoppingItemRepository extends ExtendableRepository<ShoppingItem> {

    /** The user's rows of the statuses, the oldest first. */
    List<ShoppingItem> findByStatus(User user, Collection<ShoppingItemStatus> statuses) throws Exception;

    /** The user's rows of the food, of any status. */
    List<ShoppingItem> findByFood(User user, Food food) throws Exception;

    /** The user's row sent with the phone's key, one taken off the list too, {@code null} for none. */
    ShoppingItem findByKey(User user, String key) throws Exception;

    /** Whether a row of any user has the uuid, one in the trash too. */
    boolean isTaken(String uuid) throws Exception;
}
