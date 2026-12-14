package com.mediai.senior.application.services;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mediai.senior.application.ports.input.FindDosesUseCase;
import com.mediai.senior.application.results.DoseHistory;
import com.mediai.senior.application.results.DoseHistory.DoseRecord;
import com.mediai.senior.application.results.DoseHistory.Status;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.repository.DoseRepository;
import com.mediai.senior.domain.repository.PrescriptionRepository;
import com.mediai.senior.domain.services.DoseScheduleCalculator;
import com.mediai.senior.domain.valueobjects.DoseAdministration;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

/// Historial de tomas: las marcadas y las que quedaron sin registro.
public final class FindDosesService implements FindDosesUseCase {

    private final PrescriptionRepository prescriptions;
    private final DoseRepository doses;
    private final DoseScheduleCalculator calculator;
    private final Clock clock;

    public FindDosesService(PrescriptionRepository prescriptions, DoseRepository doses,
            DoseScheduleCalculator calculator, Clock clock) {
        this.prescriptions = prescriptions;
        this.doses = doses;
        this.calculator = calculator;
        this.clock = clock;
    }

    @Override
    public DoseHistory execute(String userId, int days) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalDate from = today.minusDays(days - 1L);
        LocalDateTime start = from.atStartOfDay();

        List<DoseAdministration> taken = doses.findBetween(userId, start, now);
        // Solo queda "sin registro" la toma que ya cerró su margen: mientras siga abierta, todavía se puede marcar.
        List<ScheduledDose> closed = calculator.dosesBetween(prescriptions.findActive(userId), start,
                now.minus(Medicine.DOSE_WINDOW));

        List<DoseRecord> records = new ArrayList<>();
        taken.forEach(dose -> records.add(new DoseRecord(dose.medicineId(), dose.medicineName(), dose.dose(),
                dose.date(), dose.date().atTime(dose.scheduledHour()), dose.administeredAt(), Status.TAKEN)));
        closed.stream()
                .filter(dose -> taken.stream().noneMatch(mark -> mark.covers(dose)))
                .forEach(dose -> records.add(new DoseRecord(dose.medicine().id(), dose.medicine().name(),
                        dose.medicine().dose(), dose.dateTime().toLocalDate(), dose.dateTime(), null,
                        Status.WITHOUT_REGISTRATION)));
        records.sort(Comparator.comparing(DoseRecord::scheduledAt).reversed());
        return new DoseHistory(from, today, records);
    }
}
