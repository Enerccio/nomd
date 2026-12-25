package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A place food is kept at home: a shelf, the fridge, the freezer, as the user names them. Its kind says how long food
 * keeps there. One place of every user is waiting (<em>To put away</em>): bought food lands there without dates; it has no
 * name of its own and no kind, and it is never deleted.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "stock_places")
public class StockPlace extends ExtendableEntity {

    /** The user's name for it, {@code null} for the waiting place. */
    @ExtendedAttribute
    @Transient
    private String name;

    /** Fridge, freezer or room; {@code null} for the waiting place. */
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private StoragePlace kind;

    @Column(nullable = false)
    private boolean waiting;

    /** Its place in the user's order; the waiting one is first. */
    @Column(nullable = false)
    private int position;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public StoragePlace getKind() {
        return kind;
    }

    public void setKind(StoragePlace kind) {
        this.kind = kind;
    }

    public boolean isWaiting() {
        return waiting;
    }

    public void setWaiting(boolean waiting) {
        this.waiting = waiting;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}
