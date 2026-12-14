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

    /// Primera toma del día: "cada 8 horas" son las 6:00, 14:00 y 22:00.
    public static final LocalTime FIRST_HOUR = LocalTime.of(6, 0);

    /// Dos días alcanzan para encontrar otra toma aunque la siguiente ya esté marcada.
    public static final Duration LOOK_AHEAD = Duration.ofDays(2);

    /// Queda sin horas si va con comidas, si es solo cuando hay un síntoma o si habría que inventarlas.
    public Medicine schedule(Medicine medicine, LocalTime firstHour) {
        OptionalInt interval = medicine.intervalBetweenDoses();
        if (medicine.asNeeded() || !medicine.mealMoments().isEmpty() || interval.isEmpty())
            return medicine.withHours(List.of());

        int hoursBetween = interval.getAsInt();
        return medicine.withHours(IntStream.range(0, 24 / hoursBetween)
                .mapToObj(dose -> firstHour.plusHours((long) dose * hoursBetween))
                .toList());
    }

    /// Compara fecha y hora para que funcione cerca de la medianoche.
    public List<ScheduledDose> dosesInWindow(List<Prescription> prescriptions, LocalDateTime now) {
        return dosesBetween(prescriptions, now.minus(Medicine.DOSE_WINDOW), now.plus(Medicine.DOSE_WINDOW));
    }

    /// De la más cercana a la más lejana.
    public List<ScheduledDose> upcomingDoses(List<Prescription> prescriptions, LocalDateTime now) {
        return dosesBetween(prescriptions, now, now.plus(LOOK_AHEAD));
    }

    /// Tomas programadas entre dos momentos, con ambos límites incluidos. Lo usa el historial.
    public List<ScheduledDose> dosesBetween(List<Prescription> prescriptions, LocalDateTime from, LocalDateTime to) {
        List<Medicine> medicines = prescriptions.stream()
                .flatMap(prescription -> prescription.activeMedicines().stream())
                .toList();
        return from.toLocalDate().datesUntil(to.toLocalDate().plusDays(1))
                .flatMap(date -> medicines.stream().flatMap(medicine -> dosesOf(medicine, date)))
                .filter(dose -> dose.medicine().isWithinTreatment(dose.dateTime()))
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
