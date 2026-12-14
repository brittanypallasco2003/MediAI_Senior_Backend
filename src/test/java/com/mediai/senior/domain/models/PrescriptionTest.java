package com.mediai.senior.domain.models;

import static com.mediai.senior.domain.Fixtures.MONDAY;
import static com.mediai.senior.domain.Fixtures.active;
import static com.mediai.senior.domain.Fixtures.every;
import static com.mediai.senior.domain.Fixtures.medicine;
import static com.mediai.senior.domain.Fixtures.pending;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.exceptions.InvalidPrescriptionStateException;

class PrescriptionTest {

    private static final LocalDate SATURDAY = LocalDate.of(2026, 12, 19);

    private final Medicine losartan = every(8, 5);
    private final Medicine metformin = medicine("Metformina", 12, null, false, List.of(), 2, "cada 12 horas");

    @Test
    void confirmingStartsTheTreatment() {
        Prescription confirmed = active(losartan);

        assertEquals(StatusEnum.ACTIVE, confirmed.status());
        assertEquals(StatusEnum.ACTIVE, confirmed.medicines().getFirst().status());
        assertEquals(MONDAY, confirmed.startDate());
        assertEquals(MONDAY, confirmed.medicines().getFirst().startDate());
        assertEquals(SATURDAY, confirmed.endDate());
    }

    @Test
    void medicinesThatWereAlreadyStartedKeepTheirDate() {
        Prescription confirmed = pending(losartan)
                .confirm(MONDAY, List.of(losartan.withStartDate(MONDAY.minusDays(2)), metformin));

        assertEquals(List.of(MONDAY.minusDays(2), MONDAY),
                confirmed.medicines().stream().map(Medicine::startDate).toList());
        assertEquals(SATURDAY.minusDays(2), confirmed.endDate());
    }

    @Test
    void endsWithTheLongestMedicine() {
        assertEquals(SATURDAY, active(every(8, 2), every(8, 5)).endDate());
    }

    @Test
    void hasNoEndWhenAnyMedicineHasNoDuration() {
        assertNull(active(every(8, 5), every(8, null)).endDate());
    }

    @Test
    void hasMedicinesThroughItsLastDay() {
        Prescription prescription = active(losartan);

        assertEquals(1, prescription.medicinesOn(SATURDAY).size());
        assertEquals(0, prescription.medicinesOn(SATURDAY.plusDays(1)).size());
        assertEquals(0, prescription.medicinesOn(MONDAY.toLocalDate().minusDays(1)).size());
        assertEquals(0, pending(losartan).medicinesOn(MONDAY.toLocalDate()).size());
    }

    @Test
    void onlyPendingPrescriptionsCanBeConfirmed() {
        Prescription confirmed = active(losartan);

        assertThrows(InvalidPrescriptionStateException.class, () -> confirmed.confirm(MONDAY, List.of(losartan)));
    }

    @Test
    void deactivatingOneMedicineKeepsTheOthers() {
        Prescription prescription = active(losartan, metformin).deactivate(List.of(losartan.id()));

        assertEquals(StatusEnum.ACTIVE, prescription.status());
        assertEquals(List.of("Metformina"), prescription.activeMedicines().stream().map(Medicine::name).toList());
        assertEquals(LocalDate.of(2026, 12, 16), prescription.endDate());
    }

    @Test
    void withoutActiveMedicinesThePrescriptionIsInactive() {
        assertEquals(StatusEnum.INACTIVE, active(losartan).deactivate(List.of(losartan.id())).status());

        Prescription deactivated = active(losartan, metformin).deactivate();
        assertEquals(StatusEnum.INACTIVE, deactivated.status());
        assertEquals(List.of(), deactivated.medicinesOn(MONDAY.toLocalDate()));
    }

    @Test
    void onlyAnUnconfirmedReadingExpires() {
        assertFalse(pending(losartan).isExpiredReadingAt(MONDAY.plusHours(24)));
        assertTrue(pending(losartan).isExpiredReadingAt(MONDAY.plusHours(24).plusSeconds(1)));
        assertFalse(active(losartan).isExpiredReadingAt(MONDAY.plusDays(3)));
    }
}
