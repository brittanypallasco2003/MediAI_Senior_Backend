package com.mediai.senior.domain.services;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.mediai.senior.domain.valueobjects.ScheduledDose;

/// Horas y fechas como se hablan: "2 de la tarde", "viernes 18 de diciembre".
final class TimeWording {

    /// No usa `Locale` para no depender de los datos de idioma del runtime.
    private static final List<String> DAYS =
            List.of("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo");
    private static final List<String> MONTHS = List.of("enero", "febrero", "marzo", "abril", "mayo", "junio",
            "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre");

    private TimeWording() {
    }

    static String momentOf(ScheduledDose dose) {
        if (dose.mealMoment() != null)
            return dose.mealMoment().phrase();
        LocalTime time = dose.dateTime().toLocalTime();
        return article(time) + hour(time);
    }

    static String dayOf(ScheduledDose dose, LocalDateTime now) {
        // De noche, "mañana a las 12 de la noche" confunde: la madrugada se entiende como esta misma noche.
        boolean tonight = dose.dateTime().getHour() < 5 && now.until(dose.dateTime(), ChronoUnit.HOURS) < 12;
        LocalDate day = dose.dateTime().toLocalDate();
        if (day.equals(now.toLocalDate()) || tonight)
            return "";
        return day.equals(now.toLocalDate().plusDays(1)) ? "mañana " : "el " + date(day) + " ";
    }

    static String article(LocalTime time) {
        return time.getHour() % 12 == 1 ? "a la " : "a las ";
    }

    static String hour(LocalTime time) {
        int hour = time.getHour();
        String partOfDay = hour == 0 ? "de la noche"
                : hour < 5 ? "de la madrugada"
                : hour < 12 ? "de la mañana"
                : hour == 12 ? "del mediodía"
                : hour < 19 ? "de la tarde"
                : "de la noche";
        String minutes = time.getMinute() == 0 ? "" : " y " + time.getMinute();
        return (hour % 12 == 0 ? 12 : hour % 12) + minutes + " " + partOfDay;
    }

    static String date(LocalDate date) {
        return DAYS.get(date.getDayOfWeek().getValue() - 1) + " " + date.getDayOfMonth()
                + " de " + MONTHS.get(date.getMonthValue() - 1);
    }
}
