package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.repository.ReviewRepository;

import java.time.LocalDate;
import java.util.List;

/**
 * The language model's reviews of periods of the diary, kept to be read again and compared with. A review is written
 * by {@link DiaryAssistantService#review}; deleting one moves it to the trash.
 */
public interface ReviewService extends ExtendableService<Review, ReviewRepository> {

    /** How many reviews a list shows at most. */
    int MAX_LIST = 200;

    /** The user's reviews, the latest period first, at most {@code limit} (at most {@link #MAX_LIST}). */
    List<Review> latest(int limit) throws Exception;

    /** Keeps a review the model wrote. */
    Review store(ReviewPeriod period, LocalDate from, LocalDate to, String question, String text, String model)
            throws Exception;
}
