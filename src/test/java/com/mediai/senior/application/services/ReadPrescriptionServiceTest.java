package com.mediai.senior.application.services;

import static com.mediai.senior.application.TestApp.OTHER_USER;
import static com.mediai.senior.application.TestApp.USER;
import static com.mediai.senior.application.TestApp.at;
import static com.mediai.senior.application.TestApp.every;
import static com.mediai.senior.application.TestApp.withInstructions;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.application.TestApp;
import com.mediai.senior.application.results.PrescriptionReading;
import com.mediai.senior.application.results.PrescriptionReading.Outcome;
import com.mediai.senior.domain.enums.Confidence;
import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.exceptions.PrescriptionNotFoundException;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.valueobjects.ReadingResult;
import com.mediai.senior.domain.valueobjects.ReadingResult.Field;
import com.mediai.senior.domain.valueobjects.ReadingResult.IllegibleReason;
import com.mediai.senior.domain.valueobjects.ReadingResult.MedicineReading;

class ReadPrescriptionServiceTest {

    private final TestApp app = new TestApp();

    @Test
    void savesTheReadingUntilTheUserConfirms() {
        PrescriptionReading reading = app.read("rx-1", every(8, "Losartán"), every(12, "Metformina"));

        assertEquals(Outcome.LEGIBLE, reading.outcome());
        assertEquals(List.of("Encontré 2 medicinas: Losartán y Metformina."), reading.message().phrases());
        assertNotNull(reading.message().audioUrl());

        Prescription saved = app.saved("rx-1");
        assertEquals(StatusEnum.PENDING, saved.status());
        assertEquals(at(14, 9, 0), saved.createdAt());
        assertNull(saved.startDate());
        assertEquals(List.of(), saved.medicines().getFirst().hours(), "Nadie ha dicho cuándo es la primera toma");
        assertTrue(saved.medicines().getFirst().needsFirstDose());
        assertNotEquals(saved.medicines().get(0).id(), saved.medicines().get(1).id());
    }

    @Test
    void theOriginalAndItsCopyAreOneMedicine() {
        PrescriptionReading reading = app.read("rx-1", every(8, "Losartán 50 mg"), every(8, "LOSARTAN 50mg"));

        assertEquals(List.of("Encontré una medicina: Losartán 50 mg."), reading.message().phrases());
        assertEquals(1, app.saved("rx-1").medicines().size());
    }

    @Test
    void dropsForEachEyeAreNotACopy() {
        app.read("rx-1", withInstructions(every(12, "Timolol"), "ojo derecho"),
                withInstructions(every(12, "Timolol"), "ojo izquierdo"));

        assertEquals(2, app.saved("rx-1").medicines().size());
    }

    @Test
    void theSamePhotoIsReadOnlyOnce() {
        PrescriptionReading first = app.read("rx-1", every(8, "Losartán"));
        Prescription saved = app.saved("rx-1");

        assertEquals(first, app.read("rx-1", every(8, "Losartán")));
        assertEquals(saved, app.saved("rx-1"));
        assertEquals(1, app.reader.calls());
    }

    @Test
    void anExpiredReadingIsReadAgain() {
        app.read("rx-1", every(8, "Losartán"));
        app.clock.set(at(15, 9, 1));

        app.read("rx-1", every(8, "Losartán"));

        assertEquals(2, app.reader.calls());
        assertEquals(at(15, 9, 1), app.saved("rx-1").createdAt());
    }

    @Test
    void theFirstIllegiblePhotoAsksForAnotherAndTheSecondForHelp() {
        app.storage.uploadPhoto(USER, "rx-1");
        app.reader.willRead(ReadingResult.illegible(IllegibleReason.DARK));

        PrescriptionReading first = app.read.execute(USER, "rx-1", 1);
        PrescriptionReading second = app.read.execute(USER, "rx-1", 2);

        assertEquals(Outcome.RETAKE_PHOTO, first.outcome());
        assertEquals(List.of("La foto salió oscura.", "Por favor, tome la foto otra vez."), first.message().phrases());
        assertEquals(Outcome.ASK_FOR_HELP, second.outcome());
        assertEquals(List.of("Pida ayuda a su farmacéutico o a un familiar."), second.message().phrases());
    }

    @Test
    void lowConfidenceSavesAndReturnsNothingFromThePrescription() {
        MedicineReading clear = every(8, "Losartán");
        MedicineReading doubtful = new MedicineReading(clear.name(), new Field<>("1 tab", Confidence.LOW),
                clear.route(), clear.form(), clear.frequency(), clear.durationDays(), clear.instructions());

        PrescriptionReading reading = app.read("rx-1", every(12, "Metformina"), doubtful);

        assertEquals(Outcome.RETAKE_PHOTO, reading.outcome());
        String spoken = String.join(" ", reading.message().phrases());
        assertFalse(spoken.contains("Losartán") || spoken.contains("Metformina") || spoken.contains("pastilla"));
        assertEquals(0, app.prescriptions.writes());
    }

    @Test
    void aPhotoFromAnotherUserDoesNotExist() {
        app.read("rx-1", every(8, "Losartán"));

        assertThrows(PrescriptionNotFoundException.class, () -> app.read.execute(OTHER_USER, "rx-1", 1));
        assertEquals(1, app.reader.calls());
    }
}
