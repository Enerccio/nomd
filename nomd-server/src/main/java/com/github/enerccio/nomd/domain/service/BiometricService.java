package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.repository.BiometricRepository;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;

public interface BiometricService extends ExtendableService<Biometric, BiometricRepository> {

    /** The user's measurements of the metric between from (included) and to (excluded), oldest first. */
    List<Biometric> findRange(String metric, Date from, Date to) throws Exception;

    /**
     * The user's measurements of the calendar day (from midnight to midnight, not the diary's day start: daily values
     * such as the night's sleep are dated at midnight), oldest first.
     */
    List<Biometric> findDay(LocalDate day) throws Exception;

    /** Records a measurement entered by hand. */
    Biometric record(String metric, double value, String unit, Date measuredAt) throws Exception;

    /** Changes the value and time of the user's measurement. */
    Biometric change(Biometric biometric, double value, Date measuredAt) throws Exception;

    /**
     * Records a photo of the body taken at the time: the image is stored as the user's resource, linked to the new
     * measurement.
     *
     * @throws IllegalArgumentException when the content is not a supported image or too large
     */
    default Biometric recordPhoto(String filename, byte[] content, Date measuredAt) throws Exception {
        return recordPhoto(filename, content, measuredAt, false);
    }

    /**
     * Records a photo of the body, private or not ({@link Biometric#isPhotoPrivate()}).
     *
     * @throws IllegalArgumentException when the content is not a supported image or too large
     */
    Biometric recordPhoto(String filename, byte[] content, Date measuredAt, boolean photoPrivate) throws Exception;

    /** Makes the user's body photo private or not. */
    Biometric setPhotoPrivate(Biometric biometric, boolean photoPrivate) throws Exception;

    /** The user's latest measurement of the metric before the time, {@code null} when there is none. */
    Biometric latest(String metric, Date before) throws Exception;

    /**
     * The weight (kg) to compute the day's exercise with: the latest measured by the end of the day, else the first
     * measured after it; {@code null} when the user never entered one.
     */
    Double weightOn(LocalDate day) throws Exception;

}
