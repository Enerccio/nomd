package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.model.impl.Receipt;

import java.util.List;

/**
 * Reads the user's receipts with their language model, one after another in the background: the page or the phone that
 * brought one may be closed, and what a stopped server left is read later ({@link #resume}).
 */
public interface ReceiptReadingService {

    /** Keeps the receipt ({@link ReceiptService#add}) and has it read. */
    Receipt add(List<ReceiptService.NewFile> files, String key) throws Exception;

    /** Has the receipt read (again); what was corrected on its draft is lost. */
    Receipt read(Receipt receipt) throws Exception;

    /** Goes on with the receipts that waited when the server stopped. Called when the inventory is looked at. */
    void resume() throws Exception;
}
