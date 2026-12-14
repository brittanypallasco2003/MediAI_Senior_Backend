package com.mediai.senior.domain.models;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.enums.StatusEnum;

/// Lo que la receta no trae queda en null o en una lista vacía, y la forma en `OTHER`: nunca se supone.
///
/// @param asNeeded             la receta dice "si hay dolor" o similar
/// @param hours                horas del día en que se repite; vacía si va con comidas, si cambian cada día, como
///                             "cada 10 horas", o si no se conocen
/// @param startDate            inicio del tratamiento; null hasta que se confirma
/// @param firstDose            primera toma, que eligió el usuario: las demás se cuentan desde ella. Es null si no va
///                             por reloj y en las recetas guardadas antes de preguntarla, que siguen sus `hours`
/// @param originalText         frecuencia tal como está escrita en la receta
/// @param hasUnreadableDetails la vía, la duración o las indicaciones no se leyeron bien
public record Medicine(
        String id,
        String name,
        String dose,
        String route,
        MedicineForm form,
        Integer waitingTimeHours,
        Integer timesPerDay,
        boolean asNeeded,
        List<MealMoment> mealMoments,
        List<LocalTime> hours,
        Integer durationDays,
        LocalDateTime startDate,
        LocalDateTime firstDose,
        String instructions,
        StatusEnum status,
        String originalText,
        boolean hasUnreadableDetails

) {

    /// Margen antes y después de la hora programada para ofrecer y marcar una toma.
    public static final Duration DOSE_WINDOW = Duration.ofHours(1);

    private static final int HOURS_PER_DAY = 24;

    /// Una semana. Un número mayor es más probable que sea un error de lectura.
    private static final int MAX_HOURS_BETWEEN_DOSES = 7 * HOURS_PER_DAY;

    public Medicine {
        form = form == null ? MedicineForm.OTHER : form;
        mealMoments = mealMoments == null ? List.of() : mealMoments.stream().distinct().sorted().toList();
        hours = hours == null ? List.of() : List.copyOf(hours);
        durationDays = durationDays != null && durationDays > 0 ? durationDays : null;
    }

    /// Vacío si la receta se contradice o si habría que inventar el intervalo, como en "5 veces al día".
    public OptionalInt hoursBetweenDoses() {
        if (!hasFrequency() || timesPerDay != null && !dividesDay(timesPerDay))
            return OptionalInt.empty();

        int interval = waitingTimeHours != null ? waitingTimeHours : HOURS_PER_DAY / timesPerDay;
        if (interval < 1 || interval > MAX_HOURS_BETWEEN_DOSES)
            return OptionalInt.empty();
        if (timesPerDay != null && interval * timesPerDay != HOURS_PER_DAY)
            return OptionalInt.empty();
        return OptionalInt.of(interval);
    }

    /// Vacío, además, si las tomas no se repiten igual todos los días, como "cada 10 horas" o "cada 48 horas".
    public OptionalInt intervalBetweenDoses() {
        OptionalInt interval = hoursBetweenDoses();
        return interval.isPresent() && dividesDay(interval.getAsInt()) ? interval : OptionalInt.empty();
    }

    /// Horas entre tomas de una medicina que va por reloj. Vacío si va con comidas o solo cuando hay un síntoma.
    public OptionalInt clockInterval() {
        return asNeeded || !mealMoments.isEmpty() ? OptionalInt.empty() : hoursBetweenDoses();
    }

    /// Va por reloj, pero nadie ha dicho desde cuándo contar.
    public boolean needsFirstDose() {
        return firstDose == null && hours.isEmpty() && clockInterval().isPresent();
    }

    /// Las comidas solo cuentan si concuerdan con la frecuencia escrita.
    public boolean followsMeals() {
        if (asNeeded || mealMoments.isEmpty())
            return false;
        if (!hasFrequency())
            return true;
        OptionalInt interval = intervalBetweenDoses();
        return interval.isPresent() && HOURS_PER_DAY / interval.getAsInt() == mealMoments.size();
    }

    public boolean hasFixedMoments() {
        return followsMeals() || firstDose != null || !hours.isEmpty();
    }

    /// El plazo son días completos de 24 horas: el total de tomas no depende de la hora en que se confirme.
    public boolean isWithinTreatment(LocalDateTime dose) {
        return startDate != null && !dose.isBefore(firstMoment())
                && endOfTreatment().map(dose::isBefore).orElse(true);
    }

    /// Vacío si la receta no indica duración o si no tiene hora fija.
    public Optional<LocalDateTime> lastDose() {
        return endOfTreatment().flatMap(end -> firstDose != null ? lastClockDose(end) : lastDailyDose(end));
    }

    /// Sin hora fija, es el día en que termina el plazo. Vacío si la receta no indica duración.
    public Optional<LocalDate> lastDay() {
        return lastDose()
                .or(() -> endOfTreatment().map(end -> end.minusNanos(1)))
                .map(LocalDateTime::toLocalDate);
    }

    /// La última toma cuenta hasta que cierra su margen.
    public boolean isInProgressAt(LocalDateTime now) {
        return status == StatusEnum.ACTIVE && startDate != null
                && lastDose().map(dose -> dose.plus(DOSE_WINDOW))
                        .or(this::endOfTreatment)
                        .map(limit -> !now.isAfter(limit))
                        .orElse(true);
    }

    /// @param newFirstDose null en las recetas que solo tienen horas
    public Medicine withSchedule(LocalDateTime newFirstDose, List<LocalTime> newHours) {
        return new Medicine(id, name, dose, route, form, waitingTimeHours, timesPerDay, asNeeded, mealMoments,
                newHours, durationDays, startDate, newFirstDose, instructions, status, originalText,
                hasUnreadableDetails);
    }

    public Medicine withStatus(StatusEnum newStatus) {
        return new Medicine(id, name, dose, route, form, waitingTimeHours, timesPerDay, asNeeded, mealMoments,
                hours, durationDays, startDate, firstDose, instructions, newStatus, originalText,
                hasUnreadableDetails);
    }

    public Medicine withId(String newId) {
        return new Medicine(newId, name, dose, route, form, waitingTimeHours, timesPerDay, asNeeded, mealMoments,
                hours, durationDays, startDate, firstDose, instructions, status, originalText,
                hasUnreadableDetails);
    }

    public Medicine withStartDate(LocalDateTime newStartDate) {
        return new Medicine(id, name, dose, route, form, waitingTimeHours, timesPerDay, asNeeded, mealMoments,
                hours, durationDays, newStartDate, firstDose, instructions, status, originalText,
                hasUnreadableDetails);
    }

    public Medicine withDetails(String newRoute, String newInstructions) {
        return new Medicine(id, name, dose, newRoute, form, waitingTimeHours, timesPerDay, asNeeded, mealMoments,
                hours, durationDays, startDate, firstDose, newInstructions, status, originalText,
                hasUnreadableDetails);
    }

    /// El plazo se cuenta desde la primera toma. Sin ella, al confirmar a las 14:30 la toma de las 14:00 todavía se
    /// ofrece y es la primera.
    private LocalDateTime firstMoment() {
        return firstDose != null ? firstDose : startDate.minus(DOSE_WINDOW);
    }

    private Optional<LocalDateTime> endOfTreatment() {
        return startDate == null || durationDays == null
                ? Optional.empty()
                : Optional.of(firstMoment().plusDays(durationDays));
    }

    private Optional<LocalDateTime> lastClockDose(LocalDateTime end) {
        return clockInterval().stream()
                .mapToObj(interval -> {
                    long hoursToLastDose = firstDose.until(end, ChronoUnit.HOURS) - 1;
                    return firstDose.plusHours(hoursToLastDose / interval * interval);
                })
                .findFirst();
    }

    /// Las tomas se repiten cada día, así que la última está en las 24 horas previas al final.
    private Optional<LocalDateTime> lastDailyDose(LocalDateTime end) {
        return Stream.of(end.toLocalDate().minusDays(1), end.toLocalDate())
                .flatMap(date -> doseTimes().map(date::atTime))
                .filter(dose -> dose.isBefore(end))
                .max(Comparator.naturalOrder());
    }

    private Stream<LocalTime> doseTimes() {
        return followsMeals() ? mealMoments.stream().map(MealMoment::referenceHour) : hours.stream();
    }

    private boolean hasFrequency() {
        return waitingTimeHours != null || timesPerDay != null;
    }

    private static boolean dividesDay(int value) {
        return value > 0 && HOURS_PER_DAY % value == 0;
    }
}
