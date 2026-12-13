package com.mediai.senior.domain.models;

import static com.mediai.senior.domain.Fixtures.activeSince;
import static com.mediai.senior.domain.Fixtures.every;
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
    }

    @Test
    void withoutDurationItNeverEnds() {
        Medicine medicine = started(every(8, null), at(14, 9, 0));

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
