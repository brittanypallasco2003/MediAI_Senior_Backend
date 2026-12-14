package com.mediai.senior.domain.services;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.valueobjects.DoseAdministration;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

public final class DoseScheduleCalculator {

    /// Alcanza para encontrar la siguiente toma de una medicina semanal aunque la de esta semana ya esté marcada.
    public static final Duration LOOK_AHEAD = Duration.ofDays(14);

    /// La madrugada se nombra al final del día: "6 de la mañana, 6 de la tarde y 12 de la noche".
    private static final int DAY_STARTS_AT = 5;

    /// Cuenta las tomas desde la primera. No cambia una medicina que ya tiene horario ni una que no va por reloj.
    public Medicine schedule(Medicine medicine, LocalDateTime firstDose) {
        return medicine.needsFirstDose()
                ? medicine.withSchedule(firstDose, dailyHours(medicine, firstDose.toLocalTime()))
                : medicine;
    }

    /// Al cambiar la cantidad de una medicina que ya se toma, el plazo empieza de nuevo pero el ritmo sigue: la
    /// primera toma es la que le tocaba. Así no se piden dos muy seguidas.
    public Medicine continueRhythm(Medicine medicine, LocalDateTime now) {
        OptionalInt interval = medicine.clockInterval();
        if (medicine.startDate() != null || medicine.firstDose() == null || interval.isEmpty())
            return medicine;
        LocalDateTime earliest = now.minus(Medicine.DOSE_WINDOW);
        LocalDateTime next = clockDoses(medicine.firstDose(), interval.getAsInt(), earliest)
                .dropWhile(dose -> dose.isBefore(earliest))
                .findFirst().orElseThrow();
        return medicine.withSchedule(next, medicine.hours());
    }

    /// Compara fecha y hora para que funcione cerca de la medianoche.
    public List<ScheduledDose> dosesInWindow(List<Prescription> prescriptions, LocalDateTime now) {
        return dosesBetween(prescriptions, now.minus(Medicine.DOSE_WINDOW), now.plus(Medicine.DOSE_WINDOW));
    }

    /// De la más cercana a la más lejana.
    public List<ScheduledDose> upcomingDoses(List<Prescription> prescriptions, LocalDateTime now) {
        return dosesBetween(prescriptions, now, now.plus(LOOK_AHEAD));
    }

    /// La próxima toma sin marcar de cada medicina, por su id. Incluye la que todavía se puede marcar.
    public Map<String, ScheduledDose> nextDoses(List<Prescription> prescriptions, List<DoseAdministration> taken,
            LocalDateTime now) {
        Map<String, ScheduledDose> next = new LinkedHashMap<>();
        notTaken(dosesBetween(prescriptions, now.minus(Medicine.DOSE_WINDOW), now.plus(LOOK_AHEAD)), taken)
                .forEach(dose -> next.putIfAbsent(dose.medicine().id(), dose));
        return next;
    }

    public List<ScheduledDose> notTaken(List<ScheduledDose> scheduled, List<DoseAdministration> taken) {
        return scheduled.stream().filter(dose -> taken.stream().noneMatch(mark -> mark.covers(dose))).toList();
    }

    /// Tomas programadas entre dos momentos, con ambos límites incluidos. Lo usa el historial.
    public List<ScheduledDose> dosesBetween(List<Prescription> prescriptions, LocalDateTime from, LocalDateTime to) {
        return prescriptions.stream()
                .flatMap(prescription -> prescription.activeMedicines().stream())
                .flatMap(medicine -> dosesOf(medicine, from, to))
                .filter(dose -> dose.medicine().isWithinTreatment(dose.dateTime()))
                .filter(dose -> !dose.dateTime().isBefore(from) && !dose.dateTime().isAfter(to))
                .sorted(Comparator.comparing(ScheduledDose::dateTime))
                .toList();
    }

    private static Stream<ScheduledDose> dosesOf(Medicine medicine, LocalDateTime from, LocalDateTime to) {
        OptionalInt interval = medicine.clockInterval();
        if (medicine.firstDose() != null && interval.isPresent())
            return clockDoses(medicine.firstDose(), interval.getAsInt(), from)
                    .takeWhile(dose -> !dose.isAfter(to))
                    .map(dose -> new ScheduledDose(medicine, dose, null));
        return from.toLocalDate().datesUntil(to.toLocalDate().plusDays(1))
                .flatMap(date -> dailyDoses(medicine, date));
    }

    private static Stream<ScheduledDose> dailyDoses(Medicine medicine, LocalDate date) {
        if (medicine.followsMeals())
            return medicine.mealMoments().stream()
                    .map(moment -> new ScheduledDose(medicine, date.atTime(moment.referenceHour()), moment));
        return medicine.hours().stream().map(hour -> new ScheduledDose(medicine, date.atTime(hour), null));
    }

    /// Sin final. Se salta las anteriores a `from`, salvo quizá una, para no recorrer un tratamiento de años.
    private static Stream<LocalDateTime> clockDoses(LocalDateTime firstDose, int interval, LocalDateTime from) {
        long skipped = Math.max(0, firstDose.until(from, ChronoUnit.HOURS) / interval);
        return Stream.iterate(firstDose.plusHours(skipped * interval), dose -> dose.plusHours(interval));
    }

    /// Vacía si las horas cambian de un día a otro, como en "cada 10 horas".
    private static List<LocalTime> dailyHours(Medicine medicine, LocalTime firstHour) {
        OptionalInt interval = medicine.intervalBetweenDoses();
        if (interval.isEmpty())
            return List.of();
        return IntStream.range(0, 24 / interval.getAsInt())
                .mapToObj(dose -> firstHour.plusHours((long) dose * interval.getAsInt()))
                .sorted(Comparator.comparing((LocalTime hour) -> hour.minusHours(DAY_STARTS_AT)))
                .toList();
    }
}
