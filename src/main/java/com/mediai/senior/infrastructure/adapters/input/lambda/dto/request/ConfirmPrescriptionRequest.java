package com.mediai.senior.infrastructure.adapters.input.lambda.dto.request;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;

/**
 * @param replacedPrescriptionId receta elegida en "Cambiar esta receta", o null
 * @param answer                 "YES" o "NO" a la pregunta de ASK_CHANGE; null si no se ha preguntado
 * @param firstDoseAt            respuesta a ASK_FIRST_DOSE, en la hora de la persona y sin zona: una fecha que termina
 *                               en "Z" está en UTC y se rechaza, porque correría todas las tomas
 */
public record ConfirmPrescriptionRequest(String replacedPrescriptionId, String answer,
        @JsonFormat(lenient = OptBoolean.FALSE) LocalDateTime firstDoseAt) {

}
