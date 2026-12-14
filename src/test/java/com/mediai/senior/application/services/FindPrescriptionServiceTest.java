package com.mediai.senior.application.services;

import static com.mediai.senior.application.TestApp.OTHER_USER;
import static com.mediai.senior.application.TestApp.USER;
import static com.mediai.senior.application.TestApp.at;
import static com.mediai.senior.application.TestApp.every;
import static com.mediai.senior.application.TestApp.timesPerDay;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.application.TestApp;
import com.mediai.senior.application.results.SpokenStep;
import com.mediai.senior.domain.enums.SpeechSpeed;

class FindPrescriptionServiceTest {

    private final TestApp app = new TestApp();

    @Test
    void numbersTheStepsOfAllPrescriptionsTogether() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(14, 10, 0));
        app.readAndConfirm("rx-2", every(12, "Metformina"), every(24, "Enalapril"));

        List<SpokenStep> steps = app.find.execute(USER, SpeechSpeed.NORMAL);

        assertEquals(List.of(1, 2, 3), steps.stream().map(step -> step.step().stepNumber()).toList());
        assertEquals(List.of(3, 3, 3), steps.stream().map(step -> step.step().totalSteps()).toList());
        assertEquals(List.of("rx-1", "rx-2", "rx-2"),
                steps.stream().map(step -> step.step().prescriptionId()).toList());
        assertEquals("Tome una pastilla de Losartán.", steps.getFirst().step().phrases().getFirst());
        steps.forEach(step -> assertNotNull(step.audioUrl()));
    }

    @Test
    void eachStepBringsItsNextDoseAndAdvancesWhenItIsTaken() {
        app.clock.set(at(14, 9, 23));
        app.read("rx-1", every(8, "Amoxicilina"), timesPerDay(5, "Aciclovir"));
        app.confirmStartingAt("rx-1", at(14, 9, 20));

        assertEquals(at(14, 9, 20), nextDose());
        assertNull(app.find.execute(USER, SpeechSpeed.NORMAL).getLast().nextDose(), "No tiene hora fija");
        assertEquals("5 veces al día", app.find.execute(USER, SpeechSpeed.NORMAL).getLast().step().frequency());

        app.registerDose.execute(USER, app.savedMedicine("rx-1").id(), at(14, 9, 20));
        assertEquals(at(14, 17, 20), nextDose());

        app.clock.set(at(14, 18, 21)); // Se le pasó la de las 17:20 y ya no se puede marcar.
        assertEquals(at(15, 1, 20), nextDose());
    }

    @Test
    void onTheLastDayItSaysWhichDoseIsTheLastOne() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(19, 5, 30));

        SpokenStep step = app.find.execute(USER, SpeechSpeed.NORMAL).getFirst();

        assertEquals(at(19, 6, 0), step.nextDose().dateTime());
        assertEquals(at(19, 6, 0), step.step().lastDose(), "Las 14:00 y las 22:00 ya no son del tratamiento");
        assertEquals(3, step.step().hours().size());
    }

    @Test
    void finishedPendingAndForeignPrescriptionsAreNotShown() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.read("rx-2", every(12, "Metformina"));

        assertEquals(1, app.find.execute(USER, SpeechSpeed.NORMAL).size());
        assertEquals(List.of(), app.find.execute(OTHER_USER, SpeechSpeed.NORMAL));

        app.clock.set(at(20, 9, 0));
        assertEquals(List.of(), app.find.execute(USER, SpeechSpeed.NORMAL));
    }

    @Test
    void repeatingReusesTheAudioAndSlowIsAnotherOne() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        SpokenStep normal = app.find.execute(USER, SpeechSpeed.NORMAL).getFirst();
        int calls = app.speech.calls();

        assertEquals(normal, app.find.execute(USER, SpeechSpeed.NORMAL).getFirst());
        assertEquals(calls, app.speech.calls());
        assertNotEquals(normal.audioUrl(), app.find.execute(USER, SpeechSpeed.SLOW).getFirst().audioUrl());
    }

    @Test
    void ifTheVoiceFailsTheStepsKeepTheirText() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.speech.fail();

        SpokenStep step = app.find.execute(USER, SpeechSpeed.NORMAL).getFirst();

        assertNull(step.audioUrl());
        assertEquals("Tome una pastilla de Losartán.", step.step().phrases().getFirst());
    }

    private LocalDateTime nextDose() {
        return app.find.execute(USER, SpeechSpeed.NORMAL).getFirst().nextDose().dateTime();
    }
}
