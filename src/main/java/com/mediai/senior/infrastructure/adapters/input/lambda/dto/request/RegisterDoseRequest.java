package com.mediai.senior.infrastructure.adapters.input.lambda.dto.request;

import java.time.LocalDateTime;

/** @param dateTime la que entregó GET /doses/current, sin modificarla: va en la hora de la persona */
public record RegisterDoseRequest(String medicineId, LocalDateTime dateTime) {

}
