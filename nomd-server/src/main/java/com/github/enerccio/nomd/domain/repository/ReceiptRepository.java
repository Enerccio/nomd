package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Receipt;

import java.time.LocalDate;
import java.util.List;

public interface ReceiptRepository extends ExtendableRepository<Receipt> {

    /** The user's receipts, the latest first. */
    List<Receipt> findLatest(User user, int limit) throws Exception;

    /** The user's receipts not confirmed yet, the oldest first. */
    List<Receipt> findOpen(User user) throws Exception;

    /** The user's receipts of the day printed on them, the oldest first. */
    List<Receipt> findByDay(User user, LocalDate day) throws Exception;

    /** The user's receipt sent with the phone's key, one in the trash too, {@code null} for none. */
    Receipt findByKey(User user, String key) throws Exception;

    /** Whether a receipt of any user has the uuid, one in the trash too. */
    boolean isTaken(String uuid) throws Exception;
}
