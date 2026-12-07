package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.*;

import java.util.Date;

/**
 * A measurement of the body at a time: weight, body fat, blood pressure, resting heart rate, sleep... {@code metric}
 * is a code ({@link #WEIGHT} and the others here, or a source's own), {@code value} is in {@code unit}.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "biometrics")
public class Biometric extends ExtendableEntity {

    public static final String WEIGHT = "weight";
    public static final String BODY_FAT = "body_fat";
    public static final String BLOOD_PRESSURE_SYSTOLIC = "bp_systolic";
    public static final String BLOOD_PRESSURE_DIASTOLIC = "bp_diastolic";
    public static final String RESTING_HEART_RATE = "resting_hr";
    public static final String SLEEP = "sleep";
    public static final String MUSCLE_MASS = "muscle_mass";
    public static final String MUSCLE_MASS_PERCENT = "muscle_mass_pct";
    public static final String HEART_RATE = "heart_rate";
    public static final String MINIMUM_HEART_RATE = "hr_min";
    public static final String BODY_WATER = "body_water";
    public static final String HEIGHT = "height";
    public static final String AVERAGE_HEART_RATE = "hr_avg";
    public static final String MAXIMUM_HEART_RATE = "hr_max";
    public static final String HEART_RATE_VARIABILITY = "hrv";
    public static final String AVERAGE_SPO2 = "spo2_avg";
    public static final String MINIMUM_SPO2 = "spo2_min";
    public static final String AVERAGE_RESPIRATION = "respiration_avg";
    public static final String SLEEP_SCORE = "sleep_score";
    public static final String RECOVERY = "recovery";
    public static final String WAIST = "waist";
    /** A photo of the body: the value is 0, the picture is {@link #getPhoto()}. */
    public static final String BODY_PHOTO = "body_photo";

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

    /** The uuid of the photo's resource (a {@link #BODY_PHOTO}). */
    @ExtendedAttribute
    @Transient
    private String photo;

    public String getPhoto() {
        return photo;
    }

    public void setPhoto(String photo) {
        this.photo = photo;
    }

    /**
     * Whether the body photo is private: the diary shows no thumbnail of it, and opening it asks first (someone may be looking at
     * the screen).
     */
    @ExtendedAttribute
    @Transient
    private Boolean photoPrivate;

    public boolean isPhotoPrivate() {
        return Boolean.TRUE.equals(photoPrivate);
    }

    public void setPhotoPrivate(boolean photoPrivate) {
        this.photoPrivate = photoPrivate ? Boolean.TRUE : null;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }
}
