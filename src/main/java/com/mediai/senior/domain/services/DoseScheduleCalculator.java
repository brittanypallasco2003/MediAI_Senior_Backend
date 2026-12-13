package com.mediai.senior.domain.services;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

public final class DoseScheduleCalculator {

    /** Primera toma del día: "cada 8 horas" son las 6:00, 14:00 y 22:00. */
    public static final LocalTime FIRST_HOUR = LocalTime.of(6, 0);

    private static final Duration WINDOW = Duration.ofHours(1);
    /** Dos días alcanzan para encontrar otra toma aunque la siguiente ya esté marcada. */
    private static final Duration LOOK_AHEAD = Duration.ofDays(2);

    /** Asigna las horas de reloj, o ninguna si la receta no permite calcularlas sin inventar. */
    public Medicine schedule(Medicine medicine, LocalTime firstHour) {
        OptionalInt interval = medicine.intervalBetweenDoses();
        if (medicine.asNeeded() || !medicine.mealMoments().isEmpty() || interval.isEmpty())
            return medicine.withHours(List.of());

        int hoursBetween = interval.getAsInt();
        return medicine.withHours(IntStream.range(0, 24 / hoursBetween)
                .mapToObj(dose -> firstHour.plusHours((long) dose * hoursBetween))
                .toList());
    }

    /** Tomas a una hora o menos de este momento. Compara fecha y hora, así funciona a medianoche. */
    public List<ScheduledDose> dosesInWindow(Prescription prescription, LocalDateTime now) {
        return dosesBetween(prescription, now.minus(WINDOW), now.plus(WINDOW));
    }

    /** Próximas tomas, de la más cercana a la más lejana. */
    public List<ScheduledDose> upcomingDoses(Prescription prescription, LocalDateTime now) {
        return dosesBetween(prescription, now, now.plus(LOOK_AHEAD));
    }

    private List<ScheduledDose> dosesBetween(Prescription prescription, LocalDateTime from, LocalDateTime to) {
        return from.toLocalDate().datesUntil(to.toLocalDate().plusDays(1))
                .flatMap(date -> prescription.medicinesOn(date).stream().flatMap(medicine -> dosesOf(medicine, date)))
                .filter(dose -> !dose.dateTime().isBefore(from) && !dose.dateTime().isAfter(to))
                .sorted(Comparator.comparing(ScheduledDose::dateTime))
                .toList();
    }

    private static Stream<ScheduledDose> dosesOf(Medicine medicine, LocalDate date) {
        if (medicine.followsMeals())
            return medicine.mealMoments().stream()
                    .map(moment -> new ScheduledDose(medicine, date.atTime(moment.referenceHour()), moment));
        return medicine.hours().stream().map(hour -> new ScheduledDose(medicine, date.atTime(hour), null));
    }
}
