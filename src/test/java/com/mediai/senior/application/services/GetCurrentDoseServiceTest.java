package com.mediai.senior.application.services;

import static com.mediai.senior.application.TestApp.USER;
import static com.mediai.senior.application.TestApp.at;
import static com.mediai.senior.application.TestApp.every;
import static com.mediai.senior.application.TestApp.timesPerDay;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.application.TestApp;
import com.mediai.senior.application.ports.input.ConfirmPrescriptionUseCase.ChangeAnswer;
import com.mediai.senior.application.results.CurrentDose;

class GetCurrentDoseServiceTest {

    private static final String NOTHING_NOW = "Ahora no le toca ninguna medicina con hora fija.";

    private final TestApp app = new TestApp();

    @Test
    void joinsWhatIsDueFromAllPrescriptions() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.readAndConfirm("rx-2", every(8, "Metformina"));

        assertEquals(List.of("Ahora tome una pastilla de Losartán, a las 2 de la tarde.",
                "Ahora tome una pastilla de Metformina, a las 2 de la tarde."), phrasesAt(at(14, 14, 10)));
        assertEquals(2, app.currentDose.execute(USER).due().size());
    }

    @Test
    void confirmingHalfAnHourLateStillOffersThatDose() {
        app.clock.set(at(14, 14, 30));
        app.readAndConfirm("rx-1", every(8, "Losartán"));

        assertEquals(at(14, 14, 0), app.currentDose.execute(USER).due().getFirst().dateTime());
    }

    @Test
    void aDoseMarkedEarlyIsNotAnnouncedAgain() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(14, 13, 30));
        take("rx-1", at(14, 14, 0));

        assertEquals(List.of(NOTHING_NOW, "Después le toca Losartán, a las 10 de la noche."),
                phrasesAt(at(14, 13, 31)));
        assertEquals(List.of(), app.currentDose.execute(USER).due());
    }

    @Test
    void photographingThePrescriptionAgainDoesNotAskForATakenDose() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(14, 14, 0));
        take("rx-1", at(14, 14, 0));

        app.readAndConfirm("rx-2", every(8, "Losartán"));
        assertEquals(List.of(), app.currentDose.execute(USER).due());

        app.read("rx-3", every(8, "Losartán", "2 tab"));
        app.confirm("rx-3", ChangeAnswer.YES);
        assertEquals("2 tab", app.savedMedicine("rx-3").dose());
        assertEquals(List.of(), app.currentDose.execute(USER).due());
    }

    @Test
    void untilTheQuestionIsAnsweredNothingChanges() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.readAndConfirm("rx-2", every(8, "Losartán", "2 tab"));

        assertEquals(List.of("Ahora tome una pastilla de Losartán, a las 2 de la tarde."), phrasesAt(at(14, 14, 0)));
    }

    @Test
    void theTwoDosesAreNeverAddedUp() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.read("rx-2", every(8, "Losartán", "2 tab"));
        app.confirm("rx-2", ChangeAnswer.NO);
        assertEquals(List.of("Ahora tome una pastilla de Losartán, a las 2 de la tarde."), phrasesAt(at(14, 14, 0)));

        app.read("rx-3", every(8, "Losartán", "2 tab"));
        app.confirm("rx-3", ChangeAnswer.YES);
        assertEquals(List.of("Ahora tome 2 pastillas de Losartán, a las 2 de la tarde."), phrasesAt(at(14, 14, 0)));
    }

    /** La receta para evaluadores del README depende de esto. */
    @Test
    void everyTwoHoursThereIsAlwaysSomethingToTake() {
        app.read("rx-1", every(2, "Lágrimas artificiales"));
        app.confirmStartingAt("rx-1", at(14, 9, 0));

        for (LocalDateTime now = at(14, 9, 0); now.isBefore(at(15, 9, 0)); now = now.plusMinutes(30)) {
            app.clock.set(now);
            assertFalse(app.currentDose.execute(USER).due().isEmpty(), "Sin tomas a las " + now);
        }
    }

    @Test
    void remembersMedicinesWithoutFixedHours() {
        app.readAndConfirm("rx-1", timesPerDay(5, "Aciclovir"));

        assertEquals(List.of(NOTHING_NOW, "Aciclovir no tiene hora fija.", "La receta dice: 5 veces al día."),
                phrasesAt(at(14, 10, 0)));
    }

    @Test
    void everyTwoDaysAnnouncesTheRightDay() {
        app.read("rx-1", every(48, "Alendronato"));
        app.confirmStartingAt("rx-1", at(14, 9, 0));
        take("rx-1", at(14, 9, 0));

        assertEquals(List.of(NOTHING_NOW,
                "Después le toca Alendronato, el miércoles 16 de diciembre a las 9 de la mañana."),
                phrasesAt(at(14, 9, 5)));
    }

    @Test
    void withoutPrescriptionsThereIsNothingToTake() {
        CurrentDose current = app.currentDose.execute(USER);

        assertEquals(List.of(), current.due());
        assertEquals(List.of(NOTHING_NOW), current.message().phrases());
    }

    private void take(String prescriptionId, LocalDateTime scheduledAt) {
        app.registerDose.execute(USER, app.savedMedicine(prescriptionId).id(), scheduledAt);
    }

    private List<String> phrasesAt(LocalDateTime now) {
        app.clock.set(now);
        return app.currentDose.execute(USER).message().phrases();
    }
}
