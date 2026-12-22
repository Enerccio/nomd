package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.ShareKind;
import com.github.enerccio.nomd.domain.collections.ShareStatus;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A food, a recipe or a meal its owner offers another user, who accepts it (a copy becomes their own) or declines it.
 * What is offered is a snapshot ({@code SharedFoods}) taken when it is offered: what the owner changes later is not in
 * it until they offer the food again, which is an update of the same row. An answered offer keeps no snapshot.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "food_shares")
public class FoodShare extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "recipientId", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private User recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ShareKind kind = ShareKind.FOOD;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ShareStatus status = ShareStatus.PENDING;

    /** The uuid of the owner's food offered, {@code null} for a meal. */
    @Column(length = 36)
    private String sourceUuid;

    /** What the food or the meal is called. */
    @ExtendedAttribute
    @Transient
    private String name;

    /** What the owner wrote to the recipient, {@code null} for nothing. */
    @ExtendedAttribute
    @Transient
    private String message;

    /** The snapshot offered (JSON of {@code SharedFoods}), {@code null} once the offer was answered. */
    @ExtendedAttribute
    @Transient
    private String content;

    /** The recipient accepted the food before: this offer is an update of it. */
    @ExtendedAttribute
    @Transient
    private Boolean update;

    /** When it was offered last, epoch milliseconds. */
    @ExtendedAttribute
    @Transient
    private Long sentAt;

    /** When the recipient answered, epoch milliseconds, {@code null} while they have not. */
    @ExtendedAttribute
    @Transient
    private Long answeredAt;

    public User getRecipient() {
        return recipient;
    }

    public void setRecipient(User recipient) {
        this.recipient = recipient;
    }

    public ShareKind getKind() {
        return kind;
    }

    public void setKind(ShareKind kind) {
        this.kind = kind;
    }

    public ShareStatus getStatus() {
        return status;
    }

    public void setStatus(ShareStatus status) {
        this.status = status;
    }

    public boolean isPending() {
        return status == ShareStatus.PENDING;
    }

    public String getSourceUuid() {
        return sourceUuid;
    }

    public void setSourceUuid(String sourceUuid) {
        this.sourceUuid = sourceUuid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public boolean isUpdate() {
        return Boolean.TRUE.equals(update);
    }

    public void setUpdate(boolean update) {
        this.update = update ? Boolean.TRUE : null;
    }

    public Long getSentAt() {
        return sentAt;
    }

    public void setSentAt(Long sentAt) {
        this.sentAt = sentAt;
    }

    public Long getAnsweredAt() {
        return answeredAt;
    }

    public void setAnsweredAt(Long answeredAt) {
        this.answeredAt = answeredAt;
    }
}
