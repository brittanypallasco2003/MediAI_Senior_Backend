package com.mediai.senior.domain.models;

import static com.mediai.senior.domain.Fixtures.activeSince;
import static com.mediai.senior.domain.Fixtures.every;
import static com.mediai.senior.domain.Fixtures.medicine;
import static com.mediai.senior.domain.Fixtures.startingAt;
import static com.mediai.senior.domain.Fixtures.timesPerDay;
import static com.mediai.senior.domain.Fixtures.unscheduled;
import static com.mediai.senior.domain.Fixtures.withMeals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.mediai.senior.domain.enums.MealMoment;

class MedicineTest {

    @ParameterizedTest
    @CsvSource({
            "2026-12-14T05:00, 2026-12-14T06:00, 2026-12-18T22:00",
            "2026-12-14T09:00, 2026-12-14T14:00, 2026-12-19T06:00",
            "2026-12-14T14:30, 2026-12-14T14:00, 2026-12-19T06:00",
            "2026-12-14T15:00, 2026-12-14T14:00, 2026-12-19T06:00",
            "2026-12-14T23:30, 2026-12-15T06:00, 2026-12-19T22:00" })
    void fiveDaysEveryEightHoursAreAlwaysFifteenDoses(LocalDateTime confirmedAt, LocalDateTime first,
            LocalDateTime last) {
        Medicine medicine = started(every(8, 5), confirmedAt);

        List<LocalDateTime> doses = confirmedAt.toLocalDate().minusDays(1).datesUntil(LocalDate.of(2026, 12, 25))
                .flatMap(date -> medicine.hours().stream().map(date::atTime))
                .filter(medicine::isWithinTreatment)
                .sorted()
                .toList();

        assertEquals(15, doses.size());
        assertEquals(first, doses.getFirst());
        assertEquals(last, doses.getLast());
        assertEquals(Optional.of(last), medicine.lastDose());
        assertEquals(Optional.of(last.toLocalDate()), medicine.lastDay());
    }

    @Test
    void mealsDecideTheLastDay() {
        assertEquals(Optional.of(day(18)), started(withMeals(1, MealMoment.BREAKFAST), at(14, 5, 0)).lastDay());
        assertEquals(Optional.of(day(19)), started(withMeals(1, MealMoment.BREAKFAST), at(14, 9, 0)).lastDay());
    }

    @Test
    void withoutFixedHoursItEndsWhenTheTermEnds() {
        assertEquals(Optional.of(day(19)), started(every(48, 5), at(14, 14, 30)).lastDay());
        assertEquals(Optional.empty(), started(every(48, 5), at(14, 14, 30)).lastDose());
    }

    @Test
    void withoutDurationItNeverEnds() {
        Medicine medicine = started(every(8, null), at(14, 9, 0));

        assertEquals(Optional.empty(), medicine.lastDose());
        assertEquals(Optional.empty(), medicine.lastDay());
        assertTrue(medicine.isWithinTreatment(at(14, 14, 0).plusYears(1)));
        assertTrue(medicine.isInProgressAt(at(14, 14, 0).plusYears(1)));
    }

    @Test
    void beforeConfirmingThereIsNoTreatment() {
        Medicine medicine = every(8, 5);

        assertFalse(medicine.isWithinTreatment(at(14, 14, 0)));
        assertFalse(medicine.isInProgressAt(at(14, 14, 0)));
        assertEquals(Optional.empty(), medicine.lastDay());
    }

    @Test
    void isInProgressUntilTheLastDoseCanNoLongerBeTaken() {
        Medicine medicine = started(every(24, 5), at(14, 5, 0));

        assertTrue(medicine.isInProgressAt(at(18, 7, 0)));
        assertFalse(medicine.isInProgressAt(at(18, 7, 1)));
    }

    @ParameterizedTest
    @CsvSource({
            "8, 2026-12-19T01:20", "10, 2026-12-18T23:20", "24, 2026-12-18T09:20",
            "48, 2026-12-18T09:20", "168, 2026-12-14T09:20" })
    void theTermIsCountedFromTheFirstDose(int hours, LocalDateTime last) {
        Medicine medicine = started(startingAt(at(14, 9, 20), every(hours, 5)), at(14, 9, 23));

        assertEquals(Optional.of(last), medicine.lastDose());
        assertEquals(Optional.of(last.toLocalDate()), medicine.lastDay());
        assertTrue(medicine.isInProgressAt(last.plusHours(1)));
        assertFalse(medicine.isInProgressAt(last.plusHours(1).plusSeconds(1)));
        assertFalse(medicine.isWithinTreatment(at(14, 9, 19)));
        assertTrue(medicine.isWithinTreatment(at(14, 9, 20)));
        assertFalse(medicine.isWithinTreatment(at(19, 9, 20)));
    }

    @ParameterizedTest
    @CsvSource({ "1, true", "5, true", "8, true", "10, true", "48, true", "168, true", "169, false", "0, false" })
    void anyIntervalUpToAWeekGoesByClock(int hours, boolean expected) {
        assertEquals(expected, unscheduled(every(hours, 5)).needsFirstDose());
    }

    @Test
    void onlyAsksForTheFirstDoseOfWhatGoesByClockAndHasNoSchedule() {
        assertTrue(unscheduled(timesPerDay(3)).needsFirstDose());

        assertFalse(every(8, 5).needsFirstDose(), "Ya tiene horas");
        assertFalse(startingAt(at(14, 9, 20), every(10, 5)).needsFirstDose(), "Ya tiene primera toma");
        assertFalse(timesPerDay(5).needsFirstDose());
        assertFalse(withMeals(1, MealMoment.LUNCH).needsFirstDose());
        assertFalse(medicine("X", 8, null, true, List.of(), 5, "si hay dolor").needsFirstDose());
        assertFalse(medicine("X", 8, 2, false, List.of(), 5, "cada 8 horas, 2 veces al día").needsFirstDose());
    }

    private static Medicine started(Medicine medicine, LocalDateTime confirmedAt) {
        return activeSince(confirmedAt, medicine).medicines().getFirst();
    }

    private static LocalDateTime at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 12, day, hour, minute);
    }

    private static LocalDate day(int day) {
        return LocalDate.of(2026, 12, day);
    }
}
