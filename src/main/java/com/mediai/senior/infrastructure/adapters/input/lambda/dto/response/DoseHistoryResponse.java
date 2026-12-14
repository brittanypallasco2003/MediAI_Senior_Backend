package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.mediai.senior.application.results.DoseHistory;

public record DoseHistoryResponse(LocalDate from, LocalDate to, List<DoseRecordResponse> doses) {

    public static DoseHistoryResponse of(DoseHistory history) {
        return new DoseHistoryResponse(history.from(), history.to(),
                history.doses().stream().map(DoseRecordResponse::of).toList());
    }

    /// @param administeredAt null si no hay registro de esa toma
    /// @param status         TAKEN o WITHOUT_REGISTRATION: sin registro no significa que no se la tomó
    public record DoseRecordResponse(String medicineId, String medicineName, String dose, LocalDate date,
            LocalDateTime scheduledAt, LocalDateTime administeredAt, String status) {

        static DoseRecordResponse of(DoseHistory.DoseRecord record) {
            return new DoseRecordResponse(record.medicineId(), record.medicineName(), record.dose(), record.date(),
                    record.scheduledAt(), record.administeredAt(), record.status().name());
        }
    }
}
