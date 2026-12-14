package com.mediai.senior.application.services;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.mediai.senior.application.ports.input.ConfirmPrescriptionUseCase;
import com.mediai.senior.application.results.PrescriptionConfirmation;
import com.mediai.senior.application.results.PrescriptionConfirmation.Outcome;
import com.mediai.senior.domain.enums.SpeechSpeed;
import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.exceptions.InvalidFirstDoseException;
import com.mediai.senior.domain.exceptions.InvalidPrescriptionStateException;
import com.mediai.senior.domain.exceptions.PrescriptionNotFoundException;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.repository.PrescriptionRepository;
import com.mediai.senior.domain.services.DoseScheduleCalculator;
import com.mediai.senior.domain.services.MedicineMatcher;
import com.mediai.senior.domain.services.PhraseBuilder;
import com.mediai.senior.domain.valueobjects.MedicineChange;
import com.mediai.senior.domain.valueobjects.MedicineComparison;

public final class ConfirmPrescriptionService implements ConfirmPrescriptionUseCase {

    /** Hasta cuándo se puede programar la primera toma. */
    private static final Duration MAX_WAIT = Duration.ofHours(24);

    private final PrescriptionRepository prescriptions;
    private final DoseScheduleCalculator calculator;
    private final MedicineMatcher matcher;
    private final PhraseBuilder phraseBuilder;
    private final VoiceService voice;
    private final Clock clock;

    public ConfirmPrescriptionService(PrescriptionRepository prescriptions, DoseScheduleCalculator calculator,
            MedicineMatcher matcher, PhraseBuilder phraseBuilder, VoiceService voice, Clock clock) {
        this.prescriptions = prescriptions;
        this.calculator = calculator;
        this.matcher = matcher;
        this.phraseBuilder = phraseBuilder;
        this.voice = voice;
        this.clock = clock;
    }

    @Override
    public PrescriptionConfirmation execute(String userId, String prescriptionId, String replacedPrescriptionId,
            ChangeAnswer answer, LocalDateTime firstDoseAt) {
        LocalDateTime now = LocalDateTime.now(clock);
        Prescription reading = prescriptions.findById(userId, prescriptionId)
                .filter(prescription -> !prescription.isExpiredReadingAt(now))
                .orElseThrow(() -> new PrescriptionNotFoundException(prescriptionId));
        if (reading.status() == StatusEnum.ACTIVE)
            return answer(Outcome.ALREADY_SAVED, phraseBuilder.alreadySaved()); // Repitió el "Sí".
        if (reading.status() != StatusEnum.PENDING)
            throw new InvalidPrescriptionStateException(reading.status());
        if (replacedPrescriptionId != null)
            requireConfirmed(userId, replacedPrescriptionId);
        LocalDateTime firstDose = firstDoseAt == null ? null : requireNear(firstDoseAt, now);

        List<Prescription> active = prescriptions.findActive(userId);
        List<Medicine> replaced = new ArrayList<>();
        List<Medicine> others = new ArrayList<>();
        for (Prescription current : active)
            current.activeMedicines().stream()
                    .filter(medicine -> medicine.isInProgressAt(now))
                    .forEach(current.id().equals(replacedPrescriptionId) ? replaced::add : others::add);

        MedicineComparison comparison = matcher.compare(reading.medicines(), replaced, others);
        List<MedicineChange> changes = comparison.changes();
        if (!changes.isEmpty() && answer != ChangeAnswer.YES && answer != ChangeAnswer.NO)
            return answer(Outcome.ASK_CHANGE, phraseBuilder.askChange(changes));

        boolean keepsCurrent = !changes.isEmpty() && answer == ChangeAnswer.NO;
        List<Medicine> accepted = keepsCurrent ? comparison.medicinesWithoutChanges() : comparison.medicines();
        boolean saves = changesSomething(accepted, comparison.unchangedIds(), replaced);
        if (saves) {
            List<Medicine> withoutFirstDose = accepted.stream().filter(Medicine::needsFirstDose).toList();
            if (!withoutFirstDose.isEmpty() && firstDose == null)
                return answer(Outcome.ASK_FIRST_DOSE, phraseBuilder.askFirstDose(withoutFirstDose));

            Set<String> movedOrChanged = ids(accepted);
            if (!keepsCurrent)
                changes.forEach(change -> movedOrChanged.addAll(ids(change.current())));
            save(reading.confirm(now, scheduled(accepted, firstDose, now)), active, replacedPrescriptionId, movedOrChanged, now);
        }

        if (keepsCurrent)
            return answer(Outcome.KEPT_CURRENT, phraseBuilder.keptCurrent(changes, saves));
        return saves
                ? answer(Outcome.CONFIRMED, phraseBuilder.prescriptionSaved())
                : answer(Outcome.ALREADY_SAVED, phraseBuilder.alreadySaved());
    }

    private List<Medicine> scheduled(List<Medicine> medicines, LocalDateTime firstDose, LocalDateTime now) {
        return medicines.stream()
                .map(medicine -> medicine.needsFirstDose()
                        ? calculator.schedule(medicine, firstDose)
                        : calculator.continueRhythm(medicine, now))
                .toList();
    }

    /** Una hora antes todavía se puede marcar, que es lo que pasa si la persona tarda en responder. */
    private static LocalDateTime requireNear(LocalDateTime firstDoseAt, LocalDateTime now) {
        LocalDateTime firstDose = firstDoseAt.truncatedTo(ChronoUnit.MINUTES);
        if (firstDose.isBefore(now.minus(Medicine.DOSE_WINDOW)) || firstDose.isAfter(now.plus(MAX_WAIT)))
            throw new InvalidFirstDoseException(firstDose);
        return firstDose;
    }

    /** Una lectura sin confirmar no es una receta que se pueda cambiar. */
    private void requireConfirmed(String userId, String prescriptionId) {
        prescriptions.findById(userId, prescriptionId)
                .filter(prescription -> prescription.status() != StatusEnum.PENDING)
                .orElseThrow(() -> new PrescriptionNotFoundException(prescriptionId));
    }

    /** Hay algo nuevo o distinto, o la receta que se cambia tenía una medicina que ya no está. */
    private static boolean changesSomething(List<Medicine> accepted, Set<String> unchangedIds,
            List<Medicine> replaced) {
        return !accepted.isEmpty()
                && (!unchangedIds.containsAll(ids(accepted))
                        || !ids(accepted).containsAll(ids(replaced)));
    }

    /** Cada medicina queda activa solo en la receta nueva. Todo se guarda junto. */
    private void save(Prescription confirmed, List<Prescription> active, String replacedPrescriptionId,
            Set<String> movedOrChanged, LocalDateTime now) {
        List<Prescription> updates = new ArrayList<>();
        for (Prescription current : active) {
            if (current.id().equals(replacedPrescriptionId)) {
                updates.add(current.deactivate());
                continue;
            }
            Set<String> outdated = current.activeMedicines().stream()
                    .filter(medicine -> movedOrChanged.contains(medicine.id())
                            || isRenewed(medicine, confirmed, now))
                    .map(Medicine::id)
                    .collect(Collectors.toSet());
            if (!outdated.isEmpty())
                updates.add(current.deactivate(outdated));
        }
        updates.add(confirmed);
        prescriptions.saveAll(updates);
    }

    /** Su plazo ya terminó y la receta nueva la trae otra vez. */
    private boolean isRenewed(Medicine medicine, Prescription confirmed, LocalDateTime now) {
        return !medicine.isInProgressAt(now)
                && confirmed.medicines().stream().anyMatch(other -> matcher.sameMedicine(medicine, other));
    }

    private static Set<String> ids(List<Medicine> medicines) {
        return medicines.stream().map(Medicine::id).collect(Collectors.toCollection(HashSet::new));
    }

    private PrescriptionConfirmation answer(Outcome outcome, List<String> phrases) {
        return new PrescriptionConfirmation(outcome, voice.speak(phrases, SpeechSpeed.NORMAL));
    }
}
