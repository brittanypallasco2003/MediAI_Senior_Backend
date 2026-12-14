package com.mediai.senior.application.services;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mediai.senior.application.ports.input.ReadPrescriptionUseCase;
import com.mediai.senior.application.ports.output.PrescriptionReaderPort;
import com.mediai.senior.application.ports.output.StoragePort;
import com.mediai.senior.application.results.PrescriptionReading;
import com.mediai.senior.application.results.PrescriptionReading.Outcome;
import com.mediai.senior.domain.enums.SpeechSpeed;
import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.exceptions.PrescriptionNotFoundException;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.repository.PrescriptionRepository;
import com.mediai.senior.domain.services.DoseScheduleCalculator;
import com.mediai.senior.domain.services.MedicineMatcher;
import com.mediai.senior.domain.services.PhraseBuilder;
import com.mediai.senior.domain.valueobjects.ReadingResult;

public final class ReadPrescriptionService implements ReadPrescriptionUseCase {

    /** Desde esta foto ilegible se deja de insistir y se sugiere pedir ayuda. */
    private static final int ATTEMPT_TO_ASK_FOR_HELP = 2;

    private final PrescriptionRepository prescriptions;
    private final StoragePort storage;
    private final PrescriptionReaderPort reader;
    private final DoseScheduleCalculator calculator;
    private final MedicineMatcher matcher;
    private final PhraseBuilder phraseBuilder;
    private final VoiceService voice;
    private final Clock clock;

    public ReadPrescriptionService(PrescriptionRepository prescriptions, StoragePort storage,
            PrescriptionReaderPort reader, DoseScheduleCalculator calculator, MedicineMatcher matcher,
            PhraseBuilder phraseBuilder, VoiceService voice, Clock clock) {
        this.prescriptions = prescriptions;
        this.storage = storage;
        this.reader = reader;
        this.calculator = calculator;
        this.matcher = matcher;
        this.phraseBuilder = phraseBuilder;
        this.voice = voice;
        this.clock = clock;
    }

    @Override
    public PrescriptionReading execute(String userId, String prescriptionId, int attempt) {
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<Prescription> alreadyRead = prescriptions.findById(userId, prescriptionId)
                .filter(saved -> !saved.isExpiredReadingAt(now));
        if (alreadyRead.isPresent())
            return found(alreadyRead.get());

        byte[] photo = storage.findPhoto(userId, prescriptionId)
                .orElseThrow(() -> new PrescriptionNotFoundException(prescriptionId));
        ReadingResult reading = reader.read(photo);
        if (!reading.isLegible())
            return illegible(reading, attempt);

        return found(prescriptions.saveReading(pending(userId, prescriptionId, reading, now)));
    }

    private Prescription pending(String userId, String prescriptionId, ReadingResult reading, LocalDateTime now) {
        List<Medicine> medicines = reading.medicines().stream()
                .map(read -> read.toMedicine(UUID.randomUUID().toString()))
                .map(medicine -> calculator.schedule(medicine, DoseScheduleCalculator.FIRST_HOUR))
                .toList();
        return new Prescription(prescriptionId, userId, StatusEnum.PENDING, now, null,
                DoseScheduleCalculator.FIRST_HOUR, null, matcher.mergeIdentical(medicines));
    }

    private PrescriptionReading found(Prescription prescription) {
        List<PrescriptionReading.ReadMedicine> read = prescription.medicines().stream()
                .map(PrescriptionReading.ReadMedicine::of)
                .toList();
        return new PrescriptionReading(Outcome.LEGIBLE,
                voice.speak(phraseBuilder.found(prescription.medicines()), SpeechSpeed.NORMAL), read);
    }

    private PrescriptionReading illegible(ReadingResult reading, int attempt) {
        return attempt >= ATTEMPT_TO_ASK_FOR_HELP
                ? answer(Outcome.ASK_FOR_HELP, phraseBuilder.askForHelp())
                : answer(Outcome.RETAKE_PHOTO, phraseBuilder.retakePhoto(reading.reason()));
    }

    private PrescriptionReading answer(Outcome outcome, List<String> phrases) {
        return new PrescriptionReading(outcome, voice.speak(phrases, SpeechSpeed.NORMAL));
    }
}
