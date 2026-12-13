package com.mediai.senior.domain.models;

import static com.mediai.senior.domain.Fixtures.MONDAY;
import static com.mediai.senior.domain.Fixtures.active;
import static com.mediai.senior.domain.Fixtures.every;
import static com.mediai.senior.domain.Fixtures.pending;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.exceptions.InvalidPrescriptionStateException;

class PrescriptionTest {

    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 18);

    @Test
    void confirmingStartsTheTreatment() {
        Prescription confirmed = pending(every(8, 5)).confirm(MONDAY);

        assertEquals(StatusEnum.ACTIVE, confirmed.status());
        assertEquals(StatusEnum.ACTIVE, confirmed.medicines().getFirst().status());
        assertEquals(MONDAY, confirmed.startDate());
        assertEquals(FRIDAY, confirmed.endDate());
    }

    @Test
    void endsWithTheLongestMedicine() {
        assertEquals(FRIDAY, active(every(8, 2), every(8, 5)).endDate());
    }

    @Test
    void hasNoEndWhenAnyMedicineHasNoDuration() {
        assertNull(active(every(8, 5), every(8, null)).endDate());
    }

    @Test
    void isActiveThroughItsLastDay() {
        Prescription prescription = active(every(8, 5));

        assertTrue(prescription.isActiveOn(FRIDAY));
        assertFalse(prescription.isActiveOn(FRIDAY.plusDays(1)));
        assertFalse(prescription.isActiveOn(MONDAY.toLocalDate().minusDays(1)));
        assertFalse(pending(every(8, 5)).isActiveOn(FRIDAY));
    }

    @Test
    void onlyPendingPrescriptionsCanBeConfirmed() {
        Prescription confirmed = active(every(8, 5));

        assertThrows(InvalidPrescriptionStateException.class, () -> confirmed.confirm(MONDAY));
    }
}
