package com.mediai.senior.application.services;

import static com.mediai.senior.application.TestApp.USER;
import static com.mediai.senior.application.TestApp.at;
import static com.mediai.senior.application.TestApp.every;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.application.TestApp;
import com.mediai.senior.application.results.DoseHistory;
import com.mediai.senior.application.results.DoseHistory.DoseRecord;
import com.mediai.senior.application.results.DoseHistory.Status;

class FindDosesServiceTest {

    private final TestApp app = new TestApp();

    @Test
    void listsTheTakenDosesAndTheOnesThatStayedWithoutRegistration() {
        app.clock.set(at(14, 9, 0));
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(14, 14, 5));
        take("rx-1", at(14, 14, 0));

        app.clock.set(at(15, 9, 0));
        DoseHistory history = app.doseHistory.execute(USER, 2);

        assertEquals(LocalDate.of(2026, 12, 14), history.from());
        assertEquals(LocalDate.of(2026, 12, 15), history.to());
        assertEquals(List.of(at(15, 6, 0), at(14, 22, 0), at(14, 14, 0)),
                history.doses().stream().map(DoseRecord::scheduledAt).toList(), "De la más reciente a la más antigua");
        assertEquals(List.of(Status.WITHOUT_REGISTRATION, Status.WITHOUT_REGISTRATION, Status.TAKEN),
                history.doses().stream().map(DoseRecord::status).toList());

        DoseRecord taken = history.doses().getLast();
        assertEquals("Losartán", taken.medicineName());
        assertEquals("1 tab", taken.dose());
        assertEquals(at(14, 14, 5), taken.administeredAt(), "La hora real en que se marcó");
        assertTrue(history.doses().getFirst().administeredAt() == null, "Sin registro no hay hora real");
    }

    @Test
    void aDoseStillInsideItsWindowCanStillBeMarked() {
        app.clock.set(at(14, 9, 0));
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(14, 14, 30));

        assertTrue(app.doseHistory.execute(USER, 1).doses().stream()
                .noneMatch(record -> record.status() == Status.WITHOUT_REGISTRATION),
                "La toma de las 2 de la tarde todavía se puede marcar");
    }

    @Test
    void onlyTheDaysAskedFor() {
        app.clock.set(at(14, 9, 0));
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(15, 9, 0));

        DoseHistory today = app.doseHistory.execute(USER, 1);
        assertEquals(LocalDate.of(2026, 12, 15), today.from());
        assertEquals(List.of(at(15, 6, 0)), today.doses().stream().map(DoseRecord::scheduledAt).toList());
    }

    @Test
    void theFirstDayOfTheTreatmentIsNotCountedBeforeItStarted() {
        app.clock.set(at(14, 9, 0));
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(15, 9, 0));

        List<LocalDateTime> scheduled = app.doseHistory.execute(USER, 2).doses().stream()
                .map(DoseRecord::scheduledAt).toList();
        assertEquals(List.of(at(15, 6, 0), at(14, 22, 0), at(14, 14, 0)), scheduled,
                "La de las 6 de la mañana del día 14 es anterior al inicio del tratamiento");
    }

    @Test
    void anotherPersonSeesNothing() {
        app.clock.set(at(14, 9, 0));
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(15, 9, 0));

        assertEquals(List.of(), app.doseHistory.execute(TestApp.OTHER_USER, 7).doses());
    }

    @Test
    void withoutPrescriptionsTheHistoryIsEmpty() {
        DoseHistory history = app.doseHistory.execute(USER, 7);

        assertEquals(List.of(), history.doses());
        assertEquals(LocalDate.of(2026, 12, 8), history.from());
        assertEquals(LocalDate.of(2026, 12, 14), history.to());
    }

    private void take(String prescriptionId, LocalDateTime scheduledAt) {
        app.registerDose.execute(USER, app.savedMedicine(prescriptionId).id(), scheduledAt);
    }
}
