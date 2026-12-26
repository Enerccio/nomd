package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.collections.StockMoveKind;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.StockItem;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface StockMoveRepository extends ExtendableRepository<StockMove> {

    /**
     * What is left of each of the lots, by their ids: the sum of its moves without those of deleted diary entries and cookings. It
     * can be below zero (two devices took the same food); a lot without moves is not in it.
     */
    Map<Long, Double> sums(Collection<Long> items) throws Exception;

    /** The moves of the lot that count, oldest first. */
    List<StockMove> findByItem(StockItem item) throws Exception;

    /** The moves the diary entry made, of an entry in the trash too, oldest first. */
    List<StockMove> findByEntry(DiaryEntry entry) throws Exception;

    /** The moves of the cooking, of one taken back too, oldest first. */
    List<StockMove> findByCooking(Cooking cooking) throws Exception;

    /** The moves of the diary entries (their ids) that took something, oldest first. */
    List<StockMove> findTaken(Collection<Long> entries) throws Exception;

    /** The user's move made with the phone's key, {@code null} for none. */
    StockMove findByKey(User user, String key) throws Exception;

    /** The user's moves of the kind on the days that count, oldest first. */
    List<StockMove> findByKind(User user, StockMoveKind kind, LocalDate from, LocalDate to) throws Exception;

}
