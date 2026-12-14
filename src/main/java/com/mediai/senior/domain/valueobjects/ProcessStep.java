package com.mediai.senior.domain.valueobjects;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;

/// Paso de una sola medicina, por ejemplo "Paso 2 de 3".
///
/// @param name           nombre de la medicina tal como quedó guardada
/// @param dose           cantidad por toma, por ejemplo "1 tableta"; null si la receta no la traía
/// @param frequency      frecuencia tal como está escrita en la receta; null si no la traía
/// @param prescriptionId receta que se cambia con "Cambiar esta receta"
/// @param hours          vacía si va con comidas, sin hora fija o a horas distintas cada día
/// @param mealMoments    vacía si va por reloj o sin hora fija
/// @param lastDose       última toma del tratamiento; null si la receta no indica duración o si no tiene hora fija
public record ProcessStep(
        int stepNumber,
        int totalSteps,
        String prescriptionId,
        String medicineId,
        String name,
        String dose,
        String frequency,
        List<String> phrases,
        MedicineForm form,
        List<LocalTime> hours,
        List<MealMoment> mealMoments,
        LocalDateTime lastDose) {

}
