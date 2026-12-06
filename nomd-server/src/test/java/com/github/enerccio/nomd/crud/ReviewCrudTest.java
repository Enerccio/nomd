package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.service.ReviewService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewCrudTest extends ExtendableCrudContract<Review> {

    @Autowired
    private ReviewService service;

    @Override
    protected OwnedService<Review, ?> service() {
        return service;
    }

    @Override
    protected Review newEntity() {
        Review review = new Review();
        review.setPeriod(ReviewPeriod.WEEK);
        review.setFromDay(LocalDate.of(2026, 11, 16));
        review.setToDay(LocalDate.of(2026, 11, 22));
        review.setText("A steady week.");
        review.setQuestion("How was the fiber?");
        review.setModel("Test model");
        return review;
    }

    @Override
    protected void assertCreated(Review loaded) {
        assertThat(loaded.getPeriod()).isEqualTo(ReviewPeriod.WEEK);
        assertThat(loaded.getFromDay()).isEqualTo(LocalDate.of(2026, 11, 16));
        assertThat(loaded.getToDay()).isEqualTo(LocalDate.of(2026, 11, 22));
        assertThat(loaded.getText()).isEqualTo("A steady week.");
        assertThat(loaded.getQuestion()).isEqualTo("How was the fiber?");
        assertThat(loaded.getModel()).isEqualTo("Test model");
    }

    @Override
    protected void modify(Review entity) {
        entity.setText("A steady week, low on fiber.");
    }

    @Override
    protected void assertModified(Review loaded) {
        assertThat(loaded.getText()).isEqualTo("A steady week, low on fiber.");
    }
}
