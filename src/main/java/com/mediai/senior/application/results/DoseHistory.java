package com.mediai.senior.application.results;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/// Tomas de un periodo, de la más reciente a la más antigua.
///
/// @param from primer día del periodo, incluido
/// @param to   último día del periodo, incluido: hoy
public record DoseHistory(LocalDate from, LocalDate to, List<DoseRecord> doses) {

    public DoseHistory {
        doses = doses == null ? List.of() : List.copyOf(doses);
    }

    /// @param administeredAt momento en que se marcó; null si no hay registro de esa toma
    /// @param dose           cantidad por toma; null si la receta no la traía
    public record DoseRecord(String medicineId, String medicineName, String dose, LocalDate date,
            LocalDateTime scheduledAt, LocalDateTime administeredAt, Status status) {

    }

    public enum Status {
        TAKEN,
        /// La toma estaba programada y nadie la marcó. No significa que no se la haya tomado.
        WITHOUT_REGISTRATION,
    }
}
