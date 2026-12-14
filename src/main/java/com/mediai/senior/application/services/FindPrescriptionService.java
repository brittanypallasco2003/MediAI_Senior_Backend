package com.mediai.senior.application.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import com.mediai.senior.application.ports.input.FindPrescriptionUseCase;
import com.mediai.senior.application.results.SpokenStep;
import com.mediai.senior.domain.enums.SpeechSpeed;
import com.mediai.senior.domain.repository.PrescriptionRepository;
import com.mediai.senior.domain.services.PhraseBuilder;

public final class FindPrescriptionService implements FindPrescriptionUseCase {

    private final PrescriptionRepository prescriptions;
    private final PhraseBuilder phraseBuilder;
    private final VoiceService voice;
    private final Clock clock;

    public FindPrescriptionService(PrescriptionRepository prescriptions, PhraseBuilder phraseBuilder,
            VoiceService voice, Clock clock) {
        this.prescriptions = prescriptions;
        this.phraseBuilder = phraseBuilder;
        this.voice = voice;
        this.clock = clock;
    }

    @Override
    public List<SpokenStep> execute(String userId, SpeechSpeed speed) {
        return phraseBuilder.steps(prescriptions.findActive(userId), LocalDate.now(clock)).stream()
                .map(step -> new SpokenStep(step, voice.speak(step.phrases(), speed).audioUrl()))
                .toList();
    }
}
