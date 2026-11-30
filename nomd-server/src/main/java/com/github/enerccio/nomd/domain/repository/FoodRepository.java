package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Food;
import java.util.List;

public interface FoodRepository extends ExtendableRepository<Food> {

    /**
     * The foods the user sees: their own and the shared ones, whose name, brand or aliases contain the text (all when
     * it is blank), the user's own first, then by name.
     */
    List<Food> findVisible(User user, String text, int limit) throws Exception;

    /** The visible foods with the barcode, the user's own first. */
    List<Food> findByBarcode(User user, String barcode) throws Exception;

    /** The visible food of the source and its id, the user's own first; {@code null} when there is none. */
    Food findBySource(User user, String source, String sourceId) throws Exception;

}
