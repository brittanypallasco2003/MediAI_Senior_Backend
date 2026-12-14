package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.time.LocalDateTime;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

/** @param mealMoment null si la toma va por hora; si no, la hora es solo de referencia y no se muestra */
public record DoseResponse(String medicineId, String name, String dose, MedicineForm form,
        LocalDateTime dateTime, MealMoment mealMoment) {

    static DoseResponse of(ScheduledDose dose) {
        return new DoseResponse(dose.medicine().id(), dose.medicine().name(), dose.medicine().dose(),
                dose.medicine().form(), dose.dateTime(), dose.mealMoment());
    }
}
