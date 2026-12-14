package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.time.LocalTime;
import java.util.List;

import com.mediai.senior.application.results.SpokenStep;
import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.valueobjects.ProcessStep;

public record TreatmentStepResponse(int stepNumber, int totalSteps, String prescriptionId, String medicineId,
        String name, String dose, MedicineForm form, List<LocalTime> hours, List<MealMoment> mealMoments,
        MessageResponse message) {

    static TreatmentStepResponse of(SpokenStep spoken) {
        ProcessStep step = spoken.step();
        return new TreatmentStepResponse(step.stepNumber(), step.totalSteps(), step.prescriptionId(),
                step.medicineId(), step.name(), step.dose(), step.form(), step.hours(), step.mealMoments(),
                new MessageResponse(step.phrases(), spoken.audioUrl()));
    }
}
