package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.llm.commons.domain.traits.Fulltextable;
import com.github.enerccio.nomd.domain.model.DayKeys;
import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * What a day has besides its entries: whether the user marked it completed (analysis uses completed days only) and a
 * note. A day without a row is simply not completed.
 */
@Entity
@Table(name = "diary_days")
public class DiaryDay extends ExtendableEntity {

    @Column(nullable = false, length = 10)
    private String day;

    @Column(nullable = false)
    private boolean completed;

    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String note;

    public LocalDate getDay() {
        return DayKeys.parse(day);
    }

    public void setDay(LocalDate day) {
        this.day = DayKeys.of(day);
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
