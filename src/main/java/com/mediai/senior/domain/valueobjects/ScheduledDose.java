package com.mediai.senior.domain.valueobjects;

import java.time.LocalDateTime;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.models.Medicine;

/// Una toma concreta de una medicina.
///
/// @param mealMoment null si va por hora de reloj; si no, la hora es solo de referencia
public record ScheduledDose(Medicine medicine, LocalDateTime dateTime, MealMoment mealMoment) {

}
