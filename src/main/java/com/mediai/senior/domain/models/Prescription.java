package com.mediai.senior.domain.models;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.exceptions.InvalidPrescriptionStateException;

/**
 * @param startDate vacía (null) hasta que el usuario confirma la lectura
 * @param endDate   último día con tomas; vacía (null) si algún medicamento no indica duración
 */
public record Prescription
(
    String id,
    String userId,
    StatusEnum status,
    LocalDateTime createdAt,
    LocalDateTime startDate,
    LocalTime startHour,
    LocalDate endDate,
    List<Medicine> medicines
)
{

    public Prescription {
        medicines = medicines == null ? List.of() : List.copyOf(medicines);
    }

    /** El tratamiento empieza cuando el usuario dice que "Sí". */
    public Prescription confirm(LocalDateTime now) {
        if (status != StatusEnum.PENDING)
            throw new InvalidPrescriptionStateException(status);

        List<Medicine> active = medicines.stream().map(medicine -> medicine.withStatus(StatusEnum.ACTIVE)).toList();
        return new Prescription(id, userId, StatusEnum.ACTIVE, createdAt, now, startHour,
                lastDay(now.toLocalDate()), active);
    }

    public boolean isActiveOn(LocalDate date) {
        return status == StatusEnum.ACTIVE
                && startDate != null && !date.isBefore(startDate.toLocalDate())
                && (endDate == null || !date.isAfter(endDate));
    }

    /** Medicamentos vigentes ese día: uno de 5 días deja de aparecer aunque los demás sigan. */
    public List<Medicine> medicinesOn(LocalDate date) {
        if (!isActiveOn(date))
            return List.of();
        return medicines.stream()
                .filter(medicine -> medicine.lastDay(startDate.toLocalDate())
                        .map(lastDay -> !date.isAfter(lastDay))
                        .orElse(true))
                .toList();
    }

    private LocalDate lastDay(LocalDate firstDay) {
        List<Optional<LocalDate>> lastDays = medicines.stream().map(medicine -> medicine.lastDay(firstDay)).toList();
        if (lastDays.stream().anyMatch(Optional::isEmpty))
            return null;
        return lastDays.stream().flatMap(Optional::stream).max(Comparator.naturalOrder()).orElse(null);
    }
}
