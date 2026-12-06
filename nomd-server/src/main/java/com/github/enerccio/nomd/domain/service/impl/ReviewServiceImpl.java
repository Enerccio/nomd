package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.repository.ReviewRepository;
import com.github.enerccio.nomd.domain.service.ReviewService;

import java.time.LocalDate;
import java.util.List;

public class ReviewServiceImpl extends ExtendableServiceImpl<Review, ReviewRepository> implements ReviewService {

    @Override
    @CommonTxReadOnly
    public List<Review> latest(int limit) throws Exception {
        return getRepository().findLatest(currentUser, Math.max(1, Math.min(limit, MAX_LIST)));
    }

    @Override
    @CommonTx
    public Review store(ReviewPeriod period, LocalDate from, LocalDate to, String question, String text, String model)
            throws Exception {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("The last day " + to + " is before the first " + from);
        }
        Review review = new Review();
        review.setPeriod(period == null ? ReviewPeriod.DAYS : period);
        review.setFromDay(from);
        review.setToDay(to);
        review.setQuestion(question == null || question.isBlank() ? null : question.strip());
        review.setText(text);
        review.setModel(model);
        return save(review);
    }
}
