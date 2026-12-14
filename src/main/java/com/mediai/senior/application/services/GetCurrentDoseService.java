package com.mediai.senior.application.services;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import com.mediai.senior.application.ports.input.GetCurrentDoseUseCase;
import com.mediai.senior.application.results.CurrentDose;
import com.mediai.senior.domain.enums.SpeechSpeed;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.repository.DoseRepository;
import com.mediai.senior.domain.repository.PrescriptionRepository;
import com.mediai.senior.domain.services.DoseScheduleCalculator;
import com.mediai.senior.domain.services.PhraseBuilder;
import com.mediai.senior.domain.valueobjects.DoseAdministration;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

public final class GetCurrentDoseService implements GetCurrentDoseUseCase {

    private final PrescriptionRepository prescriptions;
    private final DoseRepository doses;
    private final DoseScheduleCalculator calculator;
    private final PhraseBuilder phraseBuilder;
    private final VoiceService voice;
    private final Clock clock;

    public GetCurrentDoseService(PrescriptionRepository prescriptions, DoseRepository doses,
            DoseScheduleCalculator calculator, PhraseBuilder phraseBuilder, VoiceService voice, Clock clock) {
        this.prescriptions = prescriptions;
        this.doses = doses;
        this.calculator = calculator;
        this.phraseBuilder = phraseBuilder;
        this.voice = voice;
        this.clock = clock;
    }

    @Override
    public CurrentDose execute(String userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Prescription> active = prescriptions.findActive(userId);
        List<DoseAdministration> taken = doses.findBetween(userId,
                now.minus(Medicine.DOSE_WINDOW), now.plus(DoseScheduleCalculator.LOOK_AHEAD));

        List<ScheduledDose> due = notTaken(calculator.dosesInWindow(active, now), taken);
        List<String> phrases = due.isEmpty() ? nothingNow(active, taken, now) : phraseBuilder.dueNow(due);
        return new CurrentDose(due, voice.speak(phrases, SpeechSpeed.NORMAL));
    }

    private List<String> nothingNow(List<Prescription> active, List<DoseAdministration> taken, LocalDateTime now) {
        List<ScheduledDose> upcoming = notTaken(calculator.upcomingDoses(active, now), taken);
        List<Medicine> today = active.stream()
                .flatMap(prescription -> prescription.medicinesOn(now.toLocalDate()).stream())
                .toList();
        return Stream.concat(
                phraseBuilder.nothingNow(upcoming, now).stream(),
                phraseBuilder.withoutFixedMoments(today).stream()).toList();
    }

    private static List<ScheduledDose> notTaken(List<ScheduledDose> scheduled, List<DoseAdministration> taken) {
        return scheduled.stream().filter(dose -> taken.stream().noneMatch(mark -> mark.covers(dose))).toList();
    }
}
