package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.ReceiptEffect;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.repository.ReceiptRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * The user's receipts: kept with their files, read in the background ({@link ReceiptReadingService}), corrected by the
 * user and confirmed, which puts the food into the inventory. What was scanned the same day is completed (its price, the
 * weight of loose goods, what is missing), never added again.
 */
public interface ReceiptService extends ExtendableService<Receipt, ReceiptRepository> {

    /** The most photos (or PDFs) of one receipt. */
    int MAX_FILES = 12;

    /** A photo (JPEG) or a PDF. */
    record NewFile(String name, byte[] content) {
    }

    /** What the receipt says of itself. */
    record Head(String shop, LocalDate day, LocalTime time, Double total, Double discount, String currency) {
    }

    /**
     * What the user bought and scanned that day and no receipt has yet: one food of one trip, with all its lots.
     *
     * @param amount how much of it no receipt has
     */
    record Scanned(Food food, String label, StockUnit unit, double amount, Double size, List<StockService.Lot> lots,
                   List<StockService.Bought> bought) {

        /** The uuid of its first lot. */
        public String item() {
            return lots.getFirst().item().getUuid();
        }

        public ShoppingTrip trip() {
            return lots.stream().map(lot -> lot.item().getTrip()).filter(java.util.Objects::nonNull).findFirst()
                    .orElse(null);
        }
    }

    /**
     * What confirming does with a line.
     *
     * @param food    the food it means, {@code null} when it goes by its name
     * @param scanned what it completes, {@code null} when it was not scanned
     * @param adds    how much is added to the inventory, in the line's unit; 0 for nothing
     */
    record Planned(ReceiptLine line, Food food, Scanned scanned, ReceiptEffect effect, double adds) {
    }

    /**
     * What confirming the receipt does.
     *
     * @param notPaid    what was scanned on the trip and is not on the receipt; it stays as it is
     * @param repeats    the receipt this one is again (shop, day, time and total), {@code null} for none
     * @param difference what the lines add up to less the total printed, {@code null} when they agree or it can't be told
     */
    record Plan(List<Planned> lines, List<Scanned> notPaid, ShoppingTrip trip, Receipt repeats, Double difference) {

        /** How many lines go to the inventory as new food, wholly or in part. */
        public long added() {
            return lines.stream().filter(line -> line.adds() > 0).count();
        }

        /** How many lines were scanned. */
        public long completed() {
            return lines.stream().filter(line -> line.scanned() != null).count();
        }
    }

    /** What is changed on a line; each {@code null} stays as it is. */
    record LineChange(Food food, String name, StockUnit unit, Double amount, Double size, Double price, Boolean out) {
    }

    /** The receipt is confirmed already, under another photo: it is added again only when the user says so. */
    class RepeatedReceiptException extends IllegalArgumentException {
        public RepeatedReceiptException(String message) {
            super(message);
        }
    }

    /**
     * Keeps a receipt with its files, to be read. The same key again answers with the receipt it brought before.
     *
     * @throws IllegalArgumentException when there are no files, or too many
     */
    Receipt add(List<NewFile> files, String key) throws Exception;

    /** The user's receipt of the uuid. @throws IllegalArgumentException when it is not theirs or gone */
    Receipt receipt(String uuid) throws Exception;

    /** The user's receipts, the latest first. */
    List<Receipt> latest(int limit) throws Exception;

    /** The receipts not confirmed yet, the oldest first. */
    List<Receipt> open() throws Exception;

    /** The photos or the PDF, in their order. */
    List<Resource> files(Receipt receipt) throws Exception;

    /** Removes the receipt's files; what was read of it stays. */
    Receipt removeFiles(Receipt receipt) throws Exception;

    /** Says how far the reading is; {@code error}: why it failed. */
    Receipt reading(Receipt receipt, ReceiptStatus status, String error) throws Exception;

    /** Keeps what was read: a draft to confirm. */
    Receipt keep(Receipt receipt, Head head, List<ReceiptLine> lines, String words) throws Exception;

    /** Corrects the shop, the day and the rest. */
    Receipt change(Receipt receipt, Head head) throws Exception;

    /**
     * Corrects a line. A food or a name says what it is, so an unreadable line, or one that was taken for no food, counts
     * then.
     */
    Receipt changeLine(Receipt receipt, int line, LineChange change) throws Exception;

    /** What was bought and scanned on the day of the receipt and has no receipt yet. */
    List<Scanned> scanned(LocalDate day, LocalTime time) throws Exception;

    /** The line with the food the user confirmed for its text in the shop, as it is when they never did. */
    ReceiptLine remember(String shop, ReceiptLine line) throws Exception;

    /** What confirming the receipt would do now. */
    Plan plan(Receipt receipt) throws Exception;

    /**
     * Confirms the receipt: what was scanned gets its price, the rest waits to be put away, bought on the receipt's day,
     * and the foods of the lines are remembered for the shop's texts.
     *
     * @param again the user says that a receipt confirmed before is to be added again
     * @throws RepeatedReceiptException when it was confirmed before and {@code again} is not set
     */
    Receipt confirm(Receipt receipt, boolean again) throws Exception;

    /** The user said which food a lot is that a receipt named: the shop's text is remembered. */
    void identified(String receipt, Integer line, Food food, Double size) throws Exception;
}
