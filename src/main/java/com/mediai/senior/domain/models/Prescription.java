package com.mediai.senior.domain.models;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.exceptions.InvalidPrescriptionStateException;

/// @param startDate null hasta que el usuario confirma la lectura
/// @param startHour null en las recetas nuevas: cada medicina guarda su primera toma
/// @param endDate   último día con tomas; null si no está confirmada o si alguna medicina no indica duración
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

    /// Una lectura sin confirmar vence después de este tiempo.
    public static final Duration READING_VALIDITY = Duration.ofHours(24);

    public Prescription {
        medicines = medicines == null ? List.of() : List.copyOf(medicines);
    }

    public boolean isExpiredReadingAt(LocalDateTime now) {
        return status == StatusEnum.PENDING && createdAt.plus(READING_VALIDITY).isBefore(now);
    }

    /// El tratamiento empieza cuando el usuario dice que "Sí".
    ///
    /// @param confirmedMedicines las que traen fecha de inicio la conservan
    public Prescription confirm(LocalDateTime now, List<Medicine> confirmedMedicines) {
        if (status != StatusEnum.PENDING)
            throw new InvalidPrescriptionStateException(status);

        List<Medicine> active = confirmedMedicines.stream()
                .map(medicine -> medicine.startDate() == null ? medicine.withStartDate(now) : medicine)
                .map(medicine -> medicine.withStatus(StatusEnum.ACTIVE))
                .toList();
        return new Prescription(id, userId, StatusEnum.ACTIVE, createdAt, now, startHour, lastDay(active), active);
    }

    /// El usuario cambió esta receta por otra.
    public Prescription deactivate() {
        return deactivate(medicines.stream().map(Medicine::id).toList());
    }

    /// Una receta sin medicinas activas también queda inactiva.
    public Prescription deactivate(Collection<String> medicineIds) {
        List<Medicine> updated = medicines.stream()
                .map(medicine -> medicineIds.contains(medicine.id())
                        ? medicine.withStatus(StatusEnum.INACTIVE)
                        : medicine)
                .toList();
        List<Medicine> remaining = updated.stream().filter(Prescription::isActive).toList();
        return remaining.isEmpty()
                ? new Prescription(id, userId, StatusEnum.INACTIVE, createdAt, startDate, startHour, endDate, updated)
                : new Prescription(id, userId, status, createdAt, startDate, startHour, lastDay(remaining), updated);
    }

    /// Incluye las medicinas cuyo plazo ya terminó.
    public List<Medicine> activeMedicines() {
        return status == StatusEnum.ACTIVE ? medicines.stream().filter(Prescription::isActive).toList() : List.of();
    }

    /// Una medicina de 5 días deja de aparecer aunque las demás sigan.
    public List<Medicine> medicinesOn(LocalDate date) {
        return activeMedicines().stream()
                .filter(medicine -> !date.isBefore(medicine.startDate().toLocalDate()))
                .filter(medicine -> medicine.lastDay().map(lastDay -> !date.isAfter(lastDay)).orElse(true))
                .toList();
    }

    private static boolean isActive(Medicine medicine) {
        return medicine.status() == StatusEnum.ACTIVE;
    }

    private static LocalDate lastDay(List<Medicine> medicines) {
        List<Optional<LocalDate>> lastDays = medicines.stream().map(Medicine::lastDay).toList();
        if (lastDays.stream().anyMatch(Optional::isEmpty))
            return null;
        return lastDays.stream().flatMap(Optional::stream).max(Comparator.naturalOrder()).orElse(null);
    }
}
