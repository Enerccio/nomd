package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.llm.commons.domain.traits.Fulltextable;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * The language model's review of a period of the diary (a week, a month or a range of days), kept so the user can
 * read it again and later reviews can compare with it. The days are columns, so the reviews of a period are found.
 */
@Entity
@Table(name = "reviews")
public class Review extends ExtendableEntity {

    /** The first day reviewed. */
    @Column(nullable = false, length = 10)
    private String fromDay;

    /** The last day reviewed (included). */
    @Column(nullable = false, length = 10)
    private String toDay;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReviewPeriod period = ReviewPeriod.DAYS;

    /** The review (Markdown). */
    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String text;

    /** What the user asked to look at besides the review, {@code null} for nothing. */
    @ExtendedAttribute
    @Transient
    private String question;

    /** The name of the model that wrote it. */
    @ExtendedAttribute
    @Transient
    private String model;

    public LocalDate getFromDay() {
        return DayKeys.parse(fromDay);
    }

    public void setFromDay(LocalDate day) {
        this.fromDay = DayKeys.of(day);
    }

    public LocalDate getToDay() {
        return DayKeys.parse(toDay);
    }

    public void setToDay(LocalDate day) {
        this.toDay = DayKeys.of(day);
    }

    public ReviewPeriod getPeriod() {
        return period;
    }

    public void setPeriod(ReviewPeriod period) {
        this.period = period;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }
}
