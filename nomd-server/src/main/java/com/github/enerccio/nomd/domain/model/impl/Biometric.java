package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.*;

import java.util.Date;

/**
 * A measurement of the body at a time: weight, body fat, blood pressure, resting heart rate, sleep... {@code metric}
 * is a code ({@link #WEIGHT} and the others here, or a source's own), {@code value} is in {@code unit}.
 */
@Entity
@Table(name = "biometrics")
public class Biometric extends ExtendableEntity {

    public static final String WEIGHT = "weight";
    public static final String BODY_FAT = "body_fat";
    public static final String BLOOD_PRESSURE_SYSTOLIC = "bp_systolic";
    public static final String BLOOD_PRESSURE_DIASTOLIC = "bp_diastolic";
    public static final String RESTING_HEART_RATE = "resting_hr";
    public static final String SLEEP = "sleep";

    @Column(nullable = false, length = 32)
    private String metric;

    @SuppressWarnings("deprecation")
    @Temporal(TemporalType.TIMESTAMP)
    @Column(nullable = false)
    private Date measuredAt;

    @Column(nullable = false)
    private double value;

    @ExtendedAttribute
    @Transient
    private String unit;

    /** Where it came from (manual, Garmin, an import). */
    @ExtendedAttribute
    @Transient
    private String origin;

    public String getMetric() {
        return metric;
    }

    public void setMetric(String metric) {
        this.metric = metric;
    }

    public Date getMeasuredAt() {
        return measuredAt;
    }

    public void setMeasuredAt(Date measuredAt) {
        this.measuredAt = measuredAt;
    }

    public double getValue() {
        return value;
    }

    public void setValue(double value) {
        this.value = value;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }
}
