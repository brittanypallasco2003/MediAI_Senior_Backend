package com.mediai.senior.domain.valueobjects;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Toma marcada con "Ya me la tomé".
 *
 * @param date           fecha programada de la toma
 * @param scheduledHour  hora programada; con la fecha identifica la toma y evita duplicarla
 * @param administeredAt momento real en que se marcó
 */
public record DoseAdministration(
        String medicineId,
        String medicineName,
        String dose,
        LocalDate date,
        LocalTime scheduledHour,
        LocalDateTime administeredAt) {

    public static DoseAdministration of(ScheduledDose scheduled, LocalDateTime administeredAt) {
        return new DoseAdministration(
                scheduled.medicine().id(),
                scheduled.medicine().name(),
                scheduled.medicine().dose(),
                scheduled.dateTime().toLocalDate(),
                scheduled.dateTime().toLocalTime(),
                administeredAt);
    }

    public boolean covers(ScheduledDose scheduled) {
        return scheduled.medicine().id().equals(medicineId)
                && scheduled.dateTime().equals(date.atTime(scheduledHour));
    }
}
