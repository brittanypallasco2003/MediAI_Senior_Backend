package com.mediai.senior.domain.valueobjects;

import java.time.LocalTime;
import java.util.List;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;

/**
 * Paso de un solo medicamento, por ejemplo "Paso 2 de 3".
 *
 * @param phrases     frases de menos de 20 palabras, en el orden en que se dicen
 * @param hours       para el ícono del momento del día; vacía si va con comidas o sin hora fija
 * @param mealMoments para el ícono del momento del día; vacía si va por horas o sin hora fija
 */
public record ProcessStep(
        int stepNumber,
        int totalSteps,
        String medicineId,
        List<String> phrases,
        MedicineForm form,
        List<LocalTime> hours,
        List<MealMoment> mealMoments) {

}
