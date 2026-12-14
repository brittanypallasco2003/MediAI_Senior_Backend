package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import com.mediai.senior.application.results.SpokenStep;
import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.valueobjects.ProcessStep;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

/**
 * @param frequency frecuencia tal como está escrita en la receta; null si no la traía
 * @param nextDose  próxima toma sin marcar; null si no tiene hora fija o si ya no le quedan
 * @param lastDose  última toma del tratamiento; null si la receta no indica duración o si no tiene hora fija
 */
public record TreatmentStepResponse(int stepNumber, int totalSteps, String prescriptionId, String medicineId,
        String name, String dose, String frequency, MedicineForm form, List<LocalTime> hours,
        List<MealMoment> mealMoments, NextDoseResponse nextDose, LocalDateTime lastDose,
        MessageResponse message) {

    static TreatmentStepResponse of(SpokenStep spoken) {
        ProcessStep step = spoken.step();
        return new TreatmentStepResponse(step.stepNumber(), step.totalSteps(), step.prescriptionId(),
                step.medicineId(), step.name(), step.dose(), step.frequency(), step.form(), step.hours(),
                step.mealMoments(), NextDoseResponse.of(spoken.nextDose()), step.lastDose(),
                new MessageResponse(step.phrases(), spoken.audioUrl()));
    }

    /** @param mealMoment null si la toma va por hora; si no, la hora es solo de referencia y no se muestra */
    public record NextDoseResponse(LocalDateTime dateTime, MealMoment mealMoment) {

        static NextDoseResponse of(ScheduledDose dose) {
            return dose == null ? null : new NextDoseResponse(dose.dateTime(), dose.mealMoment());
        }
    }
}
