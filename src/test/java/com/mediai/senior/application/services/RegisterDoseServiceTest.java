package com.mediai.senior.application.services;

import static com.mediai.senior.application.TestApp.OTHER_USER;
import static com.mediai.senior.application.TestApp.USER;
import static com.mediai.senior.application.TestApp.at;
import static com.mediai.senior.application.TestApp.every;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mediai.senior.application.TestApp;
import com.mediai.senior.domain.exceptions.DoseNotFoundException;
import com.mediai.senior.domain.valueobjects.DoseAdministration;

class RegisterDoseServiceTest {

    private static final LocalDateTime TWO_PM = at(14, 14, 0);

    private final TestApp app = new TestApp();
    private String medicineId;

    @BeforeEach
    void confirmPrescription() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        medicineId = app.savedMedicine("rx-1").id();
        app.clock.set(at(14, 14, 20));
    }

    @Test
    void savesTheScheduledAndTheRealTime() {
        app.registerDose.execute(USER, medicineId, TWO_PM);

        assertEquals(List.of(new DoseAdministration(medicineId, "Losartán", "1 tab", TWO_PM.toLocalDate(),
                TWO_PM.toLocalTime(), at(14, 14, 20))), app.doses.all());
    }

    @Test
    void repeatingDoesNotDuplicateEvenAfterTheWindow() {
        app.registerDose.execute(USER, medicineId, TWO_PM);
        app.clock.set(at(14, 16, 0));
        app.registerDose.execute(USER, medicineId, TWO_PM);

        assertEquals(1, app.doses.all().size());
        assertEquals(at(14, 14, 20), app.doses.all().getFirst().administeredAt());
    }

    @Test
    void onlyARealDoseOfTheCurrentWindowIsAccepted() {
        for (LocalDateTime scheduledAt : List.of(at(14, 14, 20), at(14, 22, 0), at(15, 14, 0)))
            assertThrows(DoseNotFoundException.class,
                    () -> app.registerDose.execute(USER, medicineId, scheduledAt));
        assertThrows(DoseNotFoundException.class, () -> app.registerDose.execute(USER, "missing", TWO_PM));
        assertThrows(DoseNotFoundException.class, () -> app.registerDose.execute(OTHER_USER, medicineId, TWO_PM));

        assertEquals(List.of(), app.doses.all());
    }
}
