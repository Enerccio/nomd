package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Food;
import java.util.List;
import java.util.Map;

public interface FoodRepository extends ExtendableRepository<Food> {

    /**
     * The foods the user sees: their own and the shared ones, whose name, brand or aliases contain the text (all when
     * it is blank), the user's own first, then by name.
     */
    List<Food> findVisible(User user, String text, int limit) throws Exception;

    /**
     * The foods matching a query of the full-text index ({@link FoodTextQuery}), not deleted: the stored shared ones only
     * (the cached foods of the reference databases and the shared foods made here), or the user's own and those, the
     * user's own first; best matches first. {@code limit <= 0} for all.
     */
    List<Food> findRanked(User user, String textQuery, boolean sharedOnly, int limit) throws Exception;

    /**
     * The words of the stored foods' full-text index (every user's: a correction found with one shows only foods the
     * user sees) starting with the prefix, each with how many foods have it; at most {@code limit} ({@code <= 0}: all).
     */
    Map<String, Integer> findTerms(String prefix, int limit) throws Exception;

    /** The shared foods (the cached copies of a reference database's foods) of the source, not deleted. */
    List<Food> findAllShared(String source) throws Exception;

    /** The visible foods with the barcode, the user's own first. */
    List<Food> findByBarcode(User user, String barcode) throws Exception;

    /** The visible food of the source and its id, the user's own first; {@code null} when there is none. */
    Food findBySource(User user, String source, String sourceId) throws Exception;

    /** The shared food (no owner) of the source and its id, deleted or not; {@code null} when there is none. */
    Food findShared(String source, String sourceId) throws Exception;

    /** How many shared foods, not deleted, each source has. */
    Map<String, Long> countSharedBySource() throws Exception;

    /** The user's own versions of shared foods (with {@code basedOn}), not deleted. */
    List<Food> findVersions(User user) throws Exception;

    /**
     * The user's own foods that are one of these foods or were copied from one of them when it was shared, not deleted,
     * the newest first.
     */
    List<Food> findSame(User user, java.util.Collection<String> uuids) throws Exception;

    /**
     * The food apart from the transaction, for changing it as a page does: what is stored can still be compared with it.
     * {@code null} when there is none.
     */
    Food findDetached(long id) throws Exception;

}
