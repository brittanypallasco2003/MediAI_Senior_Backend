package com.mediai.senior.domain.models;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.enums.StatusEnum;

/**
 * Los datos que la receta no trae quedan en null o en una lista vacía; nunca se suponen.
 *
 * @param asNeeded             la receta dice "si hay dolor" o similar
 * @param hours                horas de reloj calculadas; vacía si no se pueden calcular sin inventar
 * @param originalText         frecuencia tal como está escrita en la receta
 * @param hasUnreadableDetails se descartó un dato secundario por confianza baja
 */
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
        String instructions,
        StatusEnum status,
        String originalText,
        boolean hasUnreadableDetails

) {

    private static final int HOURS_PER_DAY = 24;

    public Medicine {
        form = form == null ? MedicineForm.OTHER : form;
        mealMoments = mealMoments == null ? List.of() : mealMoments.stream().distinct().sorted().toList();
        hours = hours == null ? List.of() : List.copyOf(hours);
        durationDays = durationDays != null && durationDays > 0 ? durationDays : null;
    }

    /**
     * Horas entre tomas, solo si se repiten igual todos los días. Queda vacío con
     * "cada 48 horas", con 5 tomas al día (24 no es divisible) o si los datos se contradicen.
     */
    public OptionalInt intervalBetweenDoses() {
        if (!hasFrequency())
            return OptionalInt.empty();
        if (timesPerDay != null && !dividesDay(timesPerDay))
            return OptionalInt.empty();

        int interval = waitingTimeHours != null ? waitingTimeHours : HOURS_PER_DAY / timesPerDay;
        if (!dividesDay(interval))
            return OptionalInt.empty();
        if (timesPerDay != null && interval * timesPerDay != HOURS_PER_DAY)
            return OptionalInt.empty();
        return OptionalInt.of(interval);
    }

    /** Indica si las tomas se guían por las comidas y eso concuerda con la frecuencia escrita. */
    public boolean followsMeals() {
        if (asNeeded || mealMoments.isEmpty())
            return false;
        if (!hasFrequency())
            return true;
        OptionalInt interval = intervalBetweenDoses();
        return interval.isPresent() && HOURS_PER_DAY / interval.getAsInt() == mealMoments.size();
    }

    public boolean hasFixedMoments() {
        return followsMeals() || !hours.isEmpty();
    }

    /** Último día de toma, contando el día de inicio. Vacío si la receta no indica duración. */
    public Optional<LocalDate> lastDay(LocalDate firstDay) {
        return Optional.ofNullable(durationDays).map(days -> firstDay.plusDays(days - 1L));
    }

    public Medicine withHours(List<LocalTime> newHours) {
        return new Medicine(id, name, dose, route, form, waitingTimeHours, timesPerDay, asNeeded, mealMoments,
                newHours, durationDays, instructions, status, originalText, hasUnreadableDetails);
    }

    public Medicine withStatus(StatusEnum newStatus) {
        return new Medicine(id, name, dose, route, form, waitingTimeHours, timesPerDay, asNeeded, mealMoments,
                hours, durationDays, instructions, newStatus, originalText, hasUnreadableDetails);
    }

    private boolean hasFrequency() {
        return waitingTimeHours != null || timesPerDay != null;
    }

    private static boolean dividesDay(int value) {
        return value > 0 && HOURS_PER_DAY % value == 0;
    }
}
