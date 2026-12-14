package com.mediai.senior.application.services;

import static com.mediai.senior.application.TestApp.OTHER_USER;
import static com.mediai.senior.application.TestApp.USER;
import static com.mediai.senior.application.TestApp.at;
import static com.mediai.senior.application.TestApp.every;
import static com.mediai.senior.application.TestApp.timesPerDay;
import static com.mediai.senior.application.TestApp.withInstructions;
import static com.mediai.senior.application.TestApp.withRoute;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.application.TestApp;
import com.mediai.senior.application.ports.input.ConfirmPrescriptionUseCase.ChangeAnswer;
import com.mediai.senior.application.results.PrescriptionConfirmation;
import com.mediai.senior.application.results.PrescriptionConfirmation.Outcome;
import com.mediai.senior.domain.enums.Confidence;
import com.mediai.senior.domain.enums.SpeechSpeed;
import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.exceptions.InvalidFirstDoseException;
import com.mediai.senior.domain.exceptions.InvalidPrescriptionStateException;
import com.mediai.senior.domain.exceptions.PrescriptionNotFoundException;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.valueobjects.ReadingResult.Field;
import com.mediai.senior.domain.valueobjects.ReadingResult.MedicineReading;

class ConfirmPrescriptionServiceTest {

    private final TestApp app = new TestApp();

    @Test
    void startsTheTreatmentNow() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));

        assertEquals(StatusEnum.ACTIVE, app.saved("rx-1").status());
        assertEquals(at(14, 9, 0), app.saved("rx-1").startDate());
        assertEquals(LocalDate.of(2026, 12, 19), app.saved("rx-1").endDate());
    }

    @Test
    void repeatingYesChangesNothing() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        int writes = app.prescriptions.writes();
        app.clock.set(at(16, 9, 0));

        assertEquals(Outcome.ALREADY_SAVED, app.confirm("rx-1", ChangeAnswer.NOT_ASKED).outcome());

        assertEquals(writes, app.prescriptions.writes());
        assertEquals(at(14, 9, 0), app.saved("rx-1").startDate());
    }

    @Test
    void readingsOlderThanOneDayCannotBeConfirmed() {
        app.read("rx-1", every(8, "Losartán"));
        app.clock.set(at(15, 9, 1));

        assertThrows(PrescriptionNotFoundException.class, () -> app.confirm("rx-1", ChangeAnswer.NOT_ASKED));
        assertEquals(List.of(), app.activeNames());
    }

    @Test
    void photographingTheSamePrescriptionAgainSavesNothing() {
        app.readAndConfirm("rx-1", every(8, "Losartán"), every(12, "Metformina"));
        Prescription original = app.saved("rx-1");
        app.clock.set(at(16, 9, 0));
        app.read("rx-2", every(8, "LOSARTAN"));
        int writes = app.prescriptions.writes();

        PrescriptionConfirmation confirmation = app.confirm("rx-2", ChangeAnswer.NOT_ASKED);

        assertEquals(Outcome.ALREADY_SAVED, confirmation.outcome());
        assertEquals(List.of("Esta receta ya está guardada."), confirmation.message().phrases());
        assertEquals(writes, app.prescriptions.writes());
        assertEquals(original, app.saved("rx-1"));
    }

    @Test
    void newMedicinesAreAddedAndTheSameOnesAreNotRestarted() {
        app.readAndConfirm("rx-1", every(8, "Losartán"), every(12, "Metformina"));
        Medicine original = app.savedMedicine("rx-1");
        app.clock.set(at(16, 9, 0));

        PrescriptionConfirmation confirmation = app.readAndConfirm("rx-2",
                every(8, "Losartán"), every(24, "Enalapril"));

        assertEquals(Outcome.CONFIRMED, confirmation.outcome());
        assertEquals(List.of("Listo, su receta quedó guardada."), confirmation.message().phrases());
        assertEquals(List.of("Metformina", "Losartán", "Enalapril"), app.activeNames());
        assertEquals(original.id(), app.savedMedicine("rx-2").id());
        assertEquals(at(14, 9, 0), app.savedMedicine("rx-2").startDate());
        assertEquals(at(16, 9, 0), app.saved("rx-2").medicines().getLast().startDate());
    }

    @Test
    void aChangedDoseIsAskedBeforeSavingAnything() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.read("rx-2", every(8, "Losartán", "2 tab"), every(24, "Enalapril"));
        int writes = app.prescriptions.writes();

        PrescriptionConfirmation confirmation = app.confirm("rx-2", ChangeAnswer.NOT_ASKED);

        assertEquals(Outcome.ASK_CHANGE, confirmation.outcome());
        assertEquals(List.of("Usted ya toma una pastilla de Losartán.", "La receta nueva dice 2 pastillas.",
                "¿Su médico le cambió la dosis?"), confirmation.message().phrases());
        assertNotNull(confirmation.message().audioUrl());
        assertEquals(writes, app.prescriptions.writes());
        assertEquals(StatusEnum.PENDING, app.saved("rx-2").status());
        assertEquals(confirmation, app.confirm("rx-2", null));
    }

    @Test
    void aChangedFrequencyOrDurationIsAlsoAsked() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));

        assertEquals(Outcome.ASK_CHANGE, app.readAndConfirm("rx-2", every(12, "Losartán")).outcome());
        assertEquals(Outcome.ASK_CHANGE, app.readAndConfirm("rx-3", lasting(7, "Losartán")).outcome());
    }

    @Test
    void severalChangesAreOneQuestion() {
        app.readAndConfirm("rx-1", every(8, "Losartán"), every(12, "Metformina"));

        assertEquals(List.of("Usted ya toma una pastilla de Losartán.", "La receta nueva dice 2 pastillas.",
                "Usted ya toma una pastilla de Metformina.", "La receta nueva dice media pastilla.",
                "¿Su médico le cambió estas dosis?"),
                app.readAndConfirm("rx-2", every(8, "Losartán", "2 tab"), every(12, "Metformina", "1/2 tab"))
                        .message().phrases());
    }

    @Test
    void yesReplacesOnlyTheChangedMedicineAndStartsItToday() {
        app.readAndConfirm("rx-1", every(8, "Losartán"), every(12, "Metformina"));
        Medicine original = app.savedMedicine("rx-1");
        app.clock.set(at(16, 9, 0));
        app.read("rx-2", every(8, "Losartán", "2 tab"));

        assertEquals(Outcome.CONFIRMED, app.confirm("rx-2", ChangeAnswer.YES).outcome());

        assertEquals(List.of("Metformina", "Losartán"), app.activeNames());
        assertEquals(StatusEnum.ACTIVE, app.saved("rx-1").status());
        assertEquals("2 tab", app.savedMedicine("rx-2").dose());
        assertEquals(original.id(), app.savedMedicine("rx-2").id());
        assertEquals(at(16, 9, 0), app.savedMedicine("rx-2").startDate());
    }

    @Test
    void noKeepsTheCurrentDoseAndAddsTheOtherMedicines() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        Prescription original = app.saved("rx-1");
        app.read("rx-2", every(8, "Losartán", "2 tab"), every(24, "Enalapril"));

        PrescriptionConfirmation confirmation = app.confirm("rx-2", ChangeAnswer.NO);

        assertEquals(Outcome.KEPT_CURRENT, confirmation.outcome());
        assertEquals(List.of("Losartán sigue igual que antes.", "Guardé lo demás de la receta nueva.",
                "Pregunte a su farmacéutico."), confirmation.message().phrases());
        assertEquals(original, app.saved("rx-1"));
        assertEquals(List.of("Losartán", "Enalapril"), app.activeNames());
    }

    @Test
    void noSavesNothingIfThereIsNothingElseToAdd() {
        app.readAndConfirm("rx-1", every(8, "Losartán"), every(12, "Metformina"));
        app.read("rx-2", every(8, "Losartán", "2 tab"), every(12, "Metformina"));
        int writes = app.prescriptions.writes();

        PrescriptionConfirmation confirmation = app.confirm("rx-2", ChangeAnswer.NO);

        assertEquals(Outcome.KEPT_CURRENT, confirmation.outcome());
        assertEquals("No guardé la receta nueva.", confirmation.message().phrases().get(1));
        assertEquals(writes, app.prescriptions.writes());
        assertEquals(List.of("Losartán", "Metformina"), app.activeNames());
    }

    @Test
    void theSameConcentrationDoesNotTouchTheOtherOne() {
        app.readAndConfirm("rx-1", every(12, "Losartán 50 mg"), every(24, "Losartán 100 mg"));

        assertEquals(Outcome.ALREADY_SAVED, app.readAndConfirm("rx-2", every(12, "Losartán 50 mg")).outcome());

        assertEquals(Outcome.CONFIRMED,
                app.readAndConfirm("rx-3", every(12, "Losartán 50 mg"), every(8, "Metformina")).outcome());
        assertEquals(List.of("Losartán 100 mg", "Losartán 50 mg", "Metformina"), app.activeNames());

        app.read("rx-4", every(12, "Losartán 50 mg", "2 tab"));
        app.confirm("rx-4", ChangeAnswer.YES);
        assertEquals(List.of("Losartán 100 mg", "Metformina", "Losartán 50 mg"), app.activeNames());
    }

    @Test
    void anotherConcentrationIsAChange() {
        app.readAndConfirm("rx-1", every(12, "Losartán 50 mg"));

        assertEquals(List.of("Usted ya toma una pastilla de Losartán 50 mg.",
                "La receta nueva dice una pastilla de Losartán 100 mg.", "¿Su médico le cambió la dosis?"),
                app.readAndConfirm("rx-2", every(12, "Losartán 100 mg")).message().phrases());

        app.confirm("rx-2", ChangeAnswer.YES);
        assertEquals(List.of("Losartán 100 mg"), app.activeNames());
    }

    @Test
    void aNewInstructionIsSavedWithoutAsking() {
        app.readAndConfirm("rx-1", every(8, "Losartán"), every(12, "Metformina"));
        Medicine original = app.savedMedicine("rx-1");
        app.clock.set(at(16, 9, 0));

        assertEquals(Outcome.CONFIRMED, app.readAndConfirm("rx-2",
                withInstructions(every(8, "Losartán"), "tomar con comida")).outcome());

        assertEquals(List.of("Metformina", "Losartán"), app.activeNames());
        assertEquals("tomar con comida", app.savedMedicine("rx-2").instructions());
        assertEquals(original.id(), app.savedMedicine("rx-2").id());
        assertEquals(original.startDate(), app.savedMedicine("rx-2").startDate());
    }

    @Test
    void anInstructionMissingInTheNewPrescriptionIsKept() {
        app.readAndConfirm("rx-1", withInstructions(every(8, "Losartán"), "tomar con comida"));

        assertEquals(Outcome.ALREADY_SAVED, app.readAndConfirm("rx-2", every(8, "Losartán")).outcome());

        app.readAndConfirm("rx-3", every(8, "Losartán"), every(12, "Metformina"));
        assertEquals("tomar con comida", app.savedMedicine("rx-3").instructions());
    }

    @Test
    void aDifferentInstructionIsAsked() {
        app.readAndConfirm("rx-1", withInstructions(every(12, "Timolol", "1 gota"), "ojo derecho"));
        app.clock.set(at(16, 9, 0));

        PrescriptionConfirmation question = app.readAndConfirm("rx-2",
                withInstructions(every(12, "Timolol", "1 gota"), "ojo izquierdo"));

        assertEquals(Outcome.ASK_CHANGE, question.outcome());
        assertEquals(List.of("Usted ya toma una gota de Timolol.", "Indicación: ojo derecho.",
                "La receta nueva dice: ojo izquierdo.", "¿Su médico le hizo este cambio?"),
                question.message().phrases());

        assertEquals(Outcome.KEPT_CURRENT, app.confirm("rx-2", ChangeAnswer.NO).outcome());
        assertEquals("ojo derecho", app.savedMedicine("rx-1").instructions());
        assertEquals(StatusEnum.PENDING, app.saved("rx-2").status());

        assertEquals(Outcome.CONFIRMED, app.confirm("rx-2", ChangeAnswer.YES).outcome());
        assertEquals(List.of("Timolol"), app.activeNames());
        assertEquals("ojo izquierdo", app.savedMedicine("rx-2").instructions());
        assertEquals(at(14, 9, 0), app.savedMedicine("rx-2").startDate());
    }

    @Test
    void changingAPrescriptionSavesItsNewInstructionWithoutAsking() {
        app.readAndConfirm("rx-1", withInstructions(every(8, "Losartán"), "en ayunas"));
        app.read("rx-2", withInstructions(every(8, "Losartán"), "con comida"));

        assertEquals(Outcome.CONFIRMED,
                app.confirm("rx-2", "rx-1", ChangeAnswer.NOT_ASKED).outcome());
        assertEquals("con comida", app.savedMedicine("rx-2").instructions());
        assertEquals(List.of("Losartán"), app.activeNames());
    }

    @Test
    void aDifferentRouteIsAskedButAnotherSpellingIsNot() {
        app.readAndConfirm("rx-1", withRoute(every(12, "Ciprofloxacina", "2 gotas"), "oftálmica"));

        assertEquals(Outcome.ALREADY_SAVED, app.readAndConfirm("rx-2",
                withRoute(every(12, "Ciprofloxacina", "2 gotas"), "vía ocular")).outcome());
        assertEquals(List.of("Usted ya usa 2 gotas de Ciprofloxacina.", "Es para los ojos.",
                "La receta nueva dice: es para los oídos.", "¿Su médico le hizo este cambio?"),
                app.readAndConfirm("rx-3", withRoute(every(12, "Ciprofloxacina", "2 gotas"), "ótica"))
                        .message().phrases());
    }

    @Test
    void differentPrescriptionsLiveTogether() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.readAndConfirm("rx-2", every(12, "Metformina"));

        assertEquals(List.of("Losartán", "Metformina"), app.activeNames());
    }

    @Test
    void twoConcentrationsInOnePrescriptionAreKept() {
        app.readAndConfirm("rx-1", every(12, "Losartán 50 mg"), every(24, "Losartán 100 mg"));

        assertEquals(List.of("Losartán 50 mg", "Losartán 100 mg"), app.activeNames());
    }

    @Test
    void aRenewedPrescriptionStartsAgainAfterTheOldOneEnds() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.clock.set(at(20, 9, 0));

        app.readAndConfirm("rx-2", every(8, "Losartán"));

        assertEquals(List.of("Losartán"), app.activeNames());
        assertEquals(at(20, 9, 0), app.savedMedicine("rx-2").startDate());
        assertNotEquals(app.savedMedicine("rx-1").id(), app.savedMedicine("rx-2").id());
    }

    @Test
    void changingAPrescriptionDeactivatesOnlyThatOne() {
        app.readAndConfirm("rx-1", every(8, "Losartán"), every(8, "Omeprazol"));
        app.readAndConfirm("rx-2", every(12, "Metformina"));
        app.read("rx-3", every(8, "Losartán"), every(24, "Enalapril"));
        app.clock.set(at(14, 10, 0));
        int writes = app.prescriptions.writes();

        assertEquals(Outcome.CONFIRMED,
                app.confirm("rx-3", "rx-1", ChangeAnswer.NOT_ASKED).outcome());

        assertEquals(StatusEnum.INACTIVE, app.saved("rx-1").status());
        assertEquals(List.of("Metformina", "Losartán", "Enalapril"), app.activeNames());
        assertEquals(at(14, 9, 0), app.savedMedicine("rx-3").startDate());
        assertEquals(writes + 1, app.prescriptions.writes());
    }

    @Test
    void changingAPrescriptionDoesNotAskAboutItsOwnMedicines() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.read("rx-2", every(8, "Losartán", "2 tab"));

        assertEquals(Outcome.CONFIRMED,
                app.confirm("rx-2", "rx-1", ChangeAnswer.NOT_ASKED).outcome());
        assertEquals(List.of("Losartán"), app.activeNames());
        assertEquals("2 tab", app.savedMedicine("rx-2").dose());
    }

    @Test
    void changingAPrescriptionStillAsksAboutTheOthers() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.readAndConfirm("rx-2", every(12, "Metformina"));
        app.read("rx-3", every(8, "Losartán", "2 tab"), every(12, "Metformina", "2 tab"));

        PrescriptionConfirmation question = app.confirm("rx-3", "rx-1", ChangeAnswer.NOT_ASKED);
        assertEquals(Outcome.ASK_CHANGE, question.outcome());
        assertEquals("Usted ya toma una pastilla de Metformina.", question.message().phrases().getFirst());
        assertEquals(3, question.message().phrases().size());

        app.confirm("rx-3", "rx-1", ChangeAnswer.NO);
        assertEquals(StatusEnum.INACTIVE, app.saved("rx-1").status());
        assertEquals("1 tab", app.savedMedicine("rx-2").dose());
        assertEquals(List.of("Metformina", "Losartán"), app.activeNames());
    }

    @Test
    void changingAPrescriptionForAShorterOneRemovesWhatIsMissing() {
        app.readAndConfirm("rx-1", every(8, "Losartán"), every(8, "Omeprazol"));
        app.read("rx-2", every(8, "Losartán"));

        assertEquals(Outcome.CONFIRMED,
                app.confirm("rx-2", "rx-1", ChangeAnswer.NOT_ASKED).outcome());
        assertEquals(List.of("Losartán"), app.activeNames());
    }

    @Test
    void aPrescriptionThatWasReplacedCannotBeConfirmedAgain() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.read("rx-2", every(8, "Losartán", "2 tab"));
        app.confirm("rx-2", ChangeAnswer.YES);

        assertThrows(InvalidPrescriptionStateException.class, () -> app.confirm("rx-1", ChangeAnswer.YES));
        assertEquals(StatusEnum.ACTIVE, app.saved("rx-2").status());
    }

    @Test
    void confirmingAPrescriptionFromAnotherUserFails() {
        app.read("rx-1", every(8, "Losartán"));
        int writes = app.prescriptions.writes();

        assertThrows(PrescriptionNotFoundException.class, 
                () -> app.confirm.execute(OTHER_USER, "rx-1", null, ChangeAnswer.NOT_ASKED, null));
        assertEquals(writes, app.prescriptions.writes());
        assertEquals(StatusEnum.PENDING, app.saved("rx-1").status());
    }

    @Test
    void replacingAPrescriptionThatIsNotConfirmedOrNotOwnFails() {
        app.read("rx-1", every(8, "Losartán"));
        app.prescriptions.saveReading(new Prescription("rx-other", OTHER_USER,
                StatusEnum.ACTIVE, at(14, 8, 0), at(14, 8, 0), null, null, List.of()));
        int writes = app.prescriptions.writes();

        for (String replaced : List.of("rx-other", "missing", "rx-1"))
            assertThrows(PrescriptionNotFoundException.class, 
                    () -> app.confirm("rx-1", replaced, ChangeAnswer.NOT_ASKED));

        assertEquals(writes, app.prescriptions.writes());
        assertEquals(StatusEnum.PENDING, app.saved("rx-1").status());
        assertEquals(StatusEnum.ACTIVE,
                app.prescriptions.findById(OTHER_USER, "rx-other").orElseThrow().status());
    }

    @Test
    void withoutTheFirstDoseItAsksAndSavesNothing() {
        app.read("rx-1", every(8, "Amoxicilina"), every(10, "Ibuprofeno"), timesPerDay(5, "Aciclovir"));
        int writes = app.prescriptions.writes();

        PrescriptionConfirmation question = app.confirmStartingAt("rx-1", null);

        assertEquals(Outcome.ASK_FIRST_DOSE, question.outcome());
        assertEquals(List.of("¿Cuándo toma la primera dosis de Amoxicilina e Ibuprofeno?"),
                question.message().phrases());
        assertEquals(writes, app.prescriptions.writes());
        assertEquals(StatusEnum.PENDING, app.saved("rx-1").status());

        assertEquals(Outcome.CONFIRMED, app.confirmStartingAt("rx-1", at(14, 9, 0).plusSeconds(30)).outcome());
        assertEquals(at(14, 9, 0), app.savedMedicine("rx-1").firstDose(), "Sin segundos");
        assertEquals(at(14, 9, 0), app.saved("rx-1").medicines().get(1).firstDose());
        assertNull(app.saved("rx-1").medicines().getLast().firstDose());
    }

    @Test
    void whatDoesNotGoByClockIsSavedWithoutAsking() {
        app.read("rx-1", timesPerDay(5, "Aciclovir"));

        assertEquals(Outcome.CONFIRMED, app.confirmStartingAt("rx-1", null).outcome());
    }

    @Test
    void theFirstDoseMustBeNear() {
        app.read("rx-1", every(8, "Losartán"));
        int writes = app.prescriptions.writes();

        for (LocalDateTime far : List.of(at(14, 7, 59), at(15, 9, 1)))
            assertThrows(InvalidFirstDoseException.class, () -> app.confirmStartingAt("rx-1", far));
        assertEquals(writes, app.prescriptions.writes());

        assertEquals(Outcome.CONFIRMED, app.confirmStartingAt("rx-1", at(15, 9, 0)).outcome());
    }

    @Test
    void aNewFrequencyAsksForTheChangeAndThenForTheFirstDose() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.read("rx-2", every(12, "Losartán"));

        assertEquals(Outcome.ASK_CHANGE, app.confirmStartingAt("rx-2", null).outcome());
        assertEquals(Outcome.ASK_FIRST_DOSE,
                app.confirm.execute(USER, "rx-2", null, ChangeAnswer.YES, null).outcome());
        assertEquals(StatusEnum.PENDING, app.saved("rx-2").status());
        assertEquals(Outcome.CONFIRMED,
                app.confirm.execute(USER, "rx-2", null, ChangeAnswer.YES, at(14, 9, 0)).outcome());
        assertEquals(at(14, 9, 0), app.savedMedicine("rx-2").firstDose());
    }

    @Test
    void answeringNoOnlyAsksForTheFirstDoseOfTheOtherMedicines() {
        app.readAndConfirm("rx-1", every(8, "Losartán"));
        app.read("rx-2", every(12, "Losartán"), every(24, "Enalapril"));

        PrescriptionConfirmation question = app.confirm.execute(USER, "rx-2", null, ChangeAnswer.NO, null);
        assertEquals(Outcome.ASK_FIRST_DOSE, question.outcome());
        assertEquals(List.of("¿Cuándo toma la primera dosis de Enalapril?"), question.message().phrases());

        assertEquals(Outcome.KEPT_CURRENT,
                app.confirm.execute(USER, "rx-2", null, ChangeAnswer.NO, at(14, 9, 0)).outcome());
    }

    @Test
    void changingOnlyTheDoseKeepsTheRhythmWithoutAsking() {
        app.read("rx-1", every(10, "Ibuprofeno"));
        app.confirmStartingAt("rx-1", at(14, 9, 0));
        app.registerDose.execute(USER, app.savedMedicine("rx-1").id(), at(14, 9, 0));
        app.clock.set(at(14, 9, 30));
        app.read("rx-2", every(10, "Ibuprofeno", "2 tab"));

        assertEquals(Outcome.CONFIRMED,
                app.confirm.execute(USER, "rx-2", null, ChangeAnswer.YES, null).outcome());

        assertEquals(List.of(), app.currentDose.execute(USER).due(), "La de las 9:00 ya está marcada");
        assertEquals(at(14, 19, 0),
                app.find.execute(USER, SpeechSpeed.NORMAL).getFirst().nextDose().dateTime());
    }

    @Test
    void photographingAgainRepairsAMedicineSavedWithoutItsFirstDose() {
        app.read("rx-1", every(10, "Ibuprofeno"));
        Prescription reading = app.saved("rx-1");
        app.prescriptions.saveAll(List.of(reading.confirm(at(14, 9, 0), reading.medicines())));
        String id = app.savedMedicine("rx-1").id();
        app.clock.set(at(14, 12, 0));
        app.read("rx-2", every(10, "Ibuprofeno"));

        assertEquals(Outcome.ASK_FIRST_DOSE, app.confirmStartingAt("rx-2", null).outcome());
        assertEquals(Outcome.CONFIRMED, app.confirmStartingAt("rx-2", at(14, 12, 0)).outcome());

        assertEquals(List.of("Ibuprofeno"), app.activeNames());
        assertEquals(id, app.savedMedicine("rx-2").id());
        assertEquals(at(14, 12, 0), app.currentDose.execute(USER).due().getFirst().dateTime());
    }

    private static MedicineReading lasting(int days, String name) {
        MedicineReading medicine = every(8, name);
        return new MedicineReading(medicine.name(), medicine.dose(), medicine.route(), medicine.form(),
                medicine.frequency(), new Field<>(days, Confidence.HIGH), medicine.instructions());
    }
}
