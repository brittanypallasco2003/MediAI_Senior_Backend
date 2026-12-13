package com.mediai.senior.infrastructure.adapters.input.lambda.dto;

import java.net.URI;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import com.mediai.senior.application.results.CurrentDose;
import com.mediai.senior.application.results.PhotoUpload;
import com.mediai.senior.application.results.PrescriptionConfirmation;
import com.mediai.senior.application.results.PrescriptionReading;
import com.mediai.senior.application.results.SpokenStep;
import com.mediai.senior.application.results.SpokenText;
import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.valueobjects.ProcessStep;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

/** Cuerpos JSON que recibe el celular. Cambiar un nombre aquí rompe el frontend. */
public final class Responses {

    private Responses() {
    }

    public record Error(String error, String mensaje) {
    }

    /** @param audio null si no se pudo generar la voz: el texto se muestra igual */
    public record Mensaje(List<String> frases, URI audio) {

        static Mensaje of(SpokenText text) {
            return new Mensaje(text.phrases(), text.audioUrl());
        }
    }

    public record Subida(String recetaId, URI urlSubida) {

        public static Subida of(PhotoUpload upload) {
            return new Subida(upload.prescriptionId(), upload.uploadUrl());
        }
    }

    public record Lectura(PrescriptionReading.Outcome resultado, Mensaje mensaje) {

        public static Lectura of(PrescriptionReading reading) {
            return new Lectura(reading.outcome(), Mensaje.of(reading.message()));
        }
    }

    public record Confirmacion(PrescriptionConfirmation.Outcome resultado, Mensaje mensaje) {

        public static Confirmacion of(PrescriptionConfirmation confirmation) {
            return new Confirmacion(confirmation.outcome(), Mensaje.of(confirmation.message()));
        }
    }

    public record Tratamiento(List<Paso> pasos) {

        public static Tratamiento of(List<SpokenStep> steps) {
            return new Tratamiento(steps.stream().map(Paso::of).toList());
        }
    }

    public record Paso(int paso, int total, String recetaId, String medicamentoId, MedicineForm forma,
            List<LocalTime> horas, List<MealMoment> momentosComida, Mensaje mensaje) {

        static Paso of(SpokenStep spoken) {
            ProcessStep step = spoken.step();
            return new Paso(step.stepNumber(), step.totalSteps(), step.prescriptionId(), step.medicineId(),
                    step.form(), step.hours(), step.mealMoments(), new Mensaje(step.phrases(), spoken.audioUrl()));
        }
    }

    public record Ahora(List<Toma> tomas, Mensaje mensaje) {

        public static Ahora of(CurrentDose current) {
            return new Ahora(current.due().stream().map(Toma::of).toList(), Mensaje.of(current.message()));
        }
    }

    /** @param momentoComida null si la toma va por hora; si no, la hora es solo de referencia y no se muestra */
    public record Toma(String medicamentoId, String nombre, String dosis, MedicineForm forma,
            LocalDateTime fechaHora, MealMoment momentoComida) {

        static Toma of(ScheduledDose dose) {
            return new Toma(dose.medicine().id(), dose.medicine().name(), dose.medicine().dose(),
                    dose.medicine().form(), dose.dateTime(), dose.mealMoment());
        }
    }
}
