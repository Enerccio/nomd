package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.transfer.NomdFile;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The inventory in nomd's data file. Not in it: the photos of unknown products and of receipts (as the foods' photos),
 * receipts not confirmed yet and the shopping trips; what lies in the basket of one is written as waiting to be put away.
 */
public interface StockTransferService {

    /** The places and lots, {@code null} when the user has no food in the inventory; {@code ref} names a food in the file. */
    NomdFile.Inventory export(Function<Food, NomdFile.FoodRef> ref) throws Exception;

    /** What the entry took, {@code null} for nothing. */
    List<NomdFile.StockTaken> taken(DiaryEntry entry) throws Exception;

    /** Resolves a food the file refers to. */
    @FunctionalInterface
    interface FoodOf {
        Food find(String what, NomdFile.FoodRef ref) throws Exception;
    }

    /**
     * Writes the places and lots of a file, over those with the same id: importing a file again changes nothing.
     *
     * @return the lots by their id in the file
     */
    Map<String, StockItem> load(NomdFile.Inventory inventory, FoodOf foods, Consumer<String> warn) throws Exception;

    /** Writes what the imported entry took from the file's lots. */
    void loadTaken(DiaryEntry entry, List<NomdFile.StockTaken> taken, Map<String, StockItem> items) throws Exception;
}
