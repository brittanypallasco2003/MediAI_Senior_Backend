package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.util.List;

import com.mediai.senior.application.results.PrescriptionReading;
import com.mediai.senior.domain.enums.MedicineForm;

/// @param medicines lo que se leyó, para mostrarlo antes de confirmar; vacía si la foto no fue legible
public record PrescriptionReadingResponse(PrescriptionReading.Outcome outcome, MessageResponse message,
        List<ReadMedicineResponse> medicines) {

    public static PrescriptionReadingResponse of(PrescriptionReading reading) {
        return new PrescriptionReadingResponse(reading.outcome(), MessageResponse.of(reading.message()),
                reading.medicines().stream().map(ReadMedicineResponse::of).toList());
    }

    /// @param dose null si la receta no la traía escrita
    public record ReadMedicineResponse(String name, String dose, MedicineForm form) {

        static ReadMedicineResponse of(PrescriptionReading.ReadMedicine medicine) {
            return new ReadMedicineResponse(medicine.name(), medicine.dose(), medicine.form());
        }
    }
}
