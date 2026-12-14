package com.mediai.senior.application.services;

import java.time.Clock;
import java.time.LocalDateTime;

import com.mediai.senior.application.ports.input.RegisterDoseUseCase;
import com.mediai.senior.domain.exceptions.DoseNotFoundException;
import com.mediai.senior.domain.repository.DoseRepository;
import com.mediai.senior.domain.repository.PrescriptionRepository;
import com.mediai.senior.domain.services.DoseScheduleCalculator;
import com.mediai.senior.domain.valueobjects.DoseAdministration;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

public final class RegisterDoseService implements RegisterDoseUseCase {

    private final PrescriptionRepository prescriptions;
    private final DoseRepository doses;
    private final DoseScheduleCalculator calculator;
    private final Clock clock;

    public RegisterDoseService(PrescriptionRepository prescriptions, DoseRepository doses,
            DoseScheduleCalculator calculator, Clock clock) {
        this.prescriptions = prescriptions;
        this.doses = doses;
        this.calculator = calculator;
        this.clock = clock;
    }

    @Override
    public void execute(String userId, String medicineId, LocalDateTime scheduledAt) {
        if (isAlreadyRegistered(userId, medicineId, scheduledAt))
            return; // Conserva la hora real de la primera vez.

        LocalDateTime now = LocalDateTime.now(clock);
        ScheduledDose dose = calculator.dosesInWindow(prescriptions.findActive(userId), now).stream()
                .filter(due -> due.medicine().id().equals(medicineId) && due.dateTime().equals(scheduledAt))
                .findFirst()
                .orElseThrow(() -> new DoseNotFoundException(medicineId, scheduledAt));
        doses.save(userId, DoseAdministration.of(dose, now));
    }

    private boolean isAlreadyRegistered(String userId, String medicineId, LocalDateTime scheduledAt) {
        return doses.findBetween(userId, scheduledAt, scheduledAt).stream()
                .anyMatch(dose -> dose.medicineId().equals(medicineId));
    }
}
