package com.mediai.senior.domain.services;

import static com.mediai.senior.domain.Fixtures.MONDAY;
import static com.mediai.senior.domain.Fixtures.active;
import static com.mediai.senior.domain.Fixtures.every;
import static com.mediai.senior.domain.Fixtures.medicine;
import static com.mediai.senior.domain.Fixtures.pending;
import static com.mediai.senior.domain.Fixtures.timesPerDay;
import static com.mediai.senior.domain.Fixtures.withMeals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.valueobjects.DoseAdministration;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

class DoseScheduleCalculatorTest {

    private final DoseScheduleCalculator calculator = new DoseScheduleCalculator();

    @Test
    void everyEightHoursStartsAtSix() {
        assertEquals(hours(6, 14, 22), every(8, 5).hours());
        assertEquals(hours(6, 14, 22), timesPerDay(3).hours());
    }

    @Test
    void oncePerDayAndFourTimesPerDay() {
        assertEquals(hours(6), timesPerDay(1).hours());
        assertEquals(hours(6, 12, 18, 0), timesPerDay(4).hours());
    }

    @ParameterizedTest
    @ValueSource(ints = { 5, 7, 9, 0, -1 })
    void timesThatDoNotDivideTheDayHaveNoHours(int times) {
        assertEquals(List.of(), timesPerDay(times).hours());
    }

    @ParameterizedTest
    @ValueSource(ints = { 48, 36, 5, 0 })
    void intervalsThatDoNotRepeatDailyHaveNoHours(int interval) {
        assertEquals(List.of(), every(interval, 5).hours());
    }

    @Test
    void asNeededHasNoHours() {
        assertEquals(List.of(), medicine("Acetaminofén", 8, null, true, List.of(), 5, "si hay dolor").hours());
    }

    @Test
    void contradictoryFrequencyHasNoHours() {
        assertEquals(List.of(), medicine("X", 8, 2, false, List.of(), 5, "cada 8 horas, 2 veces al día").hours());
    }

    @Test
    void mealsReplaceClockHours() {
        var medicine = withMeals(2, MealMoment.DINNER, MealMoment.BREAKFAST);

        assertEquals(List.of(), medicine.hours());
        assertTrue(medicine.followsMeals());
        assertEquals(List.of(MealMoment.BREAKFAST, MealMoment.DINNER), medicine.mealMoments());
    }

    @Test
    void mealsThatContradictTheFrequencyAreNotScheduled() {
        assertFalse(withMeals(3, MealMoment.BREAKFAST).hasFixedMoments());
        assertFalse(medicine("X", 48, null, false, List.of(MealMoment.BREAKFAST), 5, "cada 48 horas").hasFixedMoments());
    }

    @Test
    void windowIncludesOneHourOnEachSide() {
        Prescription prescription = active(every(8, 5));

        assertEquals(1, calculator.dosesInWindow(List.of(prescription), at(14, 13, 0)).size());
        assertEquals(1, calculator.dosesInWindow(List.of(prescription), at(14, 15, 0)).size());
        assertEquals(0, calculator.dosesInWindow(List.of(prescription), at(14, 12, 59)).size());
        assertEquals(0, calculator.dosesInWindow(List.of(prescription), at(14, 15, 1)).size());
    }

    @Test
    void windowCrossesMidnight() {
        Prescription prescription = active(timesPerDay(4));

        assertEquals(List.of(at(15, 0, 0)), times(calculator.dosesInWindow(List.of(prescription), at(14, 23, 30))));
        assertEquals(List.of(at(15, 0, 0)), times(calculator.dosesInWindow(List.of(prescription), at(15, 0, 30))));
    }

    @Test
    void mealDosesUseTheReferenceHour() {
        List<ScheduledDose> doses = calculator.dosesInWindow(
                List.of(active(withMeals(null, MealMoment.LUNCH))), at(14, 12, 30));

        assertEquals(List.of(at(14, 12, 0)), times(doses));
        assertEquals(MealMoment.LUNCH, doses.getFirst().mealMoment());
    }

    @Test
    void treatmentStopsAfterItsLastDose() {
        Prescription prescription = active(every(8, 5));

        assertEquals(1, calculator.dosesInWindow(List.of(prescription), at(19, 6, 0)).size());
        assertEquals(0, calculator.dosesInWindow(List.of(prescription), at(19, 14, 0)).size());
        assertEquals(List.of(), calculator.upcomingDoses(List.of(prescription), at(19, 6, 30)));
    }

    @Test
    void joinsTheDosesOfSeveralPrescriptions() {
        Prescription first = active(medicine("Losartán", 24, null, false, List.of(), 5, ""));
        Prescription second = active(medicine("Metformina", 12, null, false, List.of(), 5, ""));

        List<ScheduledDose> doses = calculator.upcomingDoses(List.of(first, second), at(14, 12, 0));

        assertEquals(List.of("Metformina", "Losartán", "Metformina", "Metformina", "Losartán", "Metformina"),
                doses.stream().map(dose -> dose.medicine().name()).toList());
        assertEquals(List.of(at(14, 18, 0), at(15, 6, 0), at(15, 6, 0), at(15, 18, 0), at(16, 6, 0), at(16, 6, 0)),
                times(doses));
    }

    @Test
    void eachMedicineEndsOnItsOwnDate() {
        Prescription prescription = active(every(8, 2), medicine("Metformina", 8, null, false, List.of(), null, ""));

        List<ScheduledDose> doses = calculator.dosesInWindow(List.of(prescription), at(16, 14, 0));

        assertEquals(List.of("Metformina"), doses.stream().map(dose -> dose.medicine().name()).toList());
    }

    @Test
    void upcomingDosesAreSortedAcrossDays() {
        List<ScheduledDose> doses = calculator.upcomingDoses(List.of(active(every(12, 5))), at(14, 20, 0));

        assertEquals(List.of(at(15, 6, 0), at(15, 18, 0), at(16, 6, 0), at(16, 18, 0)), times(doses));
    }

    @Test
    void pendingPrescriptionHasNoDoses() {
        assertEquals(List.of(), calculator.dosesInWindow(List.of(pending(every(8, 5))), MONDAY.withHour(14)));
    }

    @Test
    void administrationCoversOnlyItsOwnDose() {
        List<ScheduledDose> doses = calculator.upcomingDoses(List.of(active(every(8, 5))), at(14, 13, 30));
        DoseAdministration taken = DoseAdministration.of(doses.getFirst(), at(14, 13, 30));

        assertTrue(taken.covers(doses.getFirst()));
        assertFalse(taken.covers(doses.get(1)));
    }

    private static List<LocalTime> hours(int... hours) {
        return java.util.Arrays.stream(hours).mapToObj(hour -> LocalTime.of(hour, 0)).toList();
    }

    private static LocalDateTime at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 12, day, hour, minute);
    }

    private static List<LocalDateTime> times(List<ScheduledDose> doses) {
        return doses.stream().map(ScheduledDose::dateTime).toList();
    }
}
