package com.mediai.senior.application.services;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.mediai.senior.application.ports.input.FindPrescriptionUseCase;
import com.mediai.senior.application.results.SpokenStep;
import com.mediai.senior.domain.enums.SpeechSpeed;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.repository.DoseRepository;
import com.mediai.senior.domain.repository.PrescriptionRepository;
import com.mediai.senior.domain.services.DoseScheduleCalculator;
import com.mediai.senior.domain.services.PhraseBuilder;
import com.mediai.senior.domain.valueobjects.DoseAdministration;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

public final class FindPrescriptionService implements FindPrescriptionUseCase {

    private final PrescriptionRepository prescriptions;
    private final DoseRepository doses;
    private final DoseScheduleCalculator calculator;
    private final PhraseBuilder phraseBuilder;
    private final VoiceService voice;
    private final Clock clock;

    public FindPrescriptionService(PrescriptionRepository prescriptions, DoseRepository doses,
            DoseScheduleCalculator calculator, PhraseBuilder phraseBuilder, VoiceService voice, Clock clock) {
        this.prescriptions = prescriptions;
        this.doses = doses;
        this.calculator = calculator;
        this.phraseBuilder = phraseBuilder;
        this.voice = voice;
        this.clock = clock;
    }

    @Override
    public List<SpokenStep> execute(String userId, SpeechSpeed speed) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Prescription> active = prescriptions.findActive(userId);
        List<DoseAdministration> taken = doses.findBetween(userId,
                now.minus(Medicine.DOSE_WINDOW), now.plus(DoseScheduleCalculator.LOOK_AHEAD));
        Map<String, ScheduledDose> next = calculator.nextDoses(active, taken, now);

        return phraseBuilder.steps(active, now.toLocalDate()).stream()
                .map(step -> new SpokenStep(step, next.get(step.medicineId()),
                        voice.speak(step.phrases(), speed).audioUrl()))
                .toList();
    }
}
