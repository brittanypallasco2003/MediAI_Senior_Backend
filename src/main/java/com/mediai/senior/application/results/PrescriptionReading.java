package com.mediai.senior.application.results;

import java.util.List;

import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.models.Medicine;

/// Si la foto no es legible, el mensaje no incluye ningún dato de la receta.
///
/// @param medicines lo que se leyó, para mostrarlo antes de confirmar; vacía si no fue legible
public record PrescriptionReading(Outcome outcome, SpokenText message, List<ReadMedicine> medicines) {

    public PrescriptionReading {
        medicines = medicines == null ? List.of() : List.copyOf(medicines);
    }

    /// Una lectura ilegible nunca trae medicinas.
    public PrescriptionReading(Outcome outcome, SpokenText message) {
        this(outcome, message, List.of());
    }

    public enum Outcome {
        LEGIBLE,
        RETAKE_PHOTO,
        ASK_FOR_HELP,
    }

    /// @param dose null si la receta no la traía escrita
    public record ReadMedicine(String name, String dose, MedicineForm form) {

        public static ReadMedicine of(Medicine medicine) {
            return new ReadMedicine(medicine.name(), medicine.dose(), medicine.form());
        }
    }
}
