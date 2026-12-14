package com.mediai.senior.infrastructure.adapters.input.lambda.dto.request;

/**
 * @param replacedPrescriptionId receta elegida en "Cambiar esta receta", o null
 * @param answer                 "YES" o "NO" a la pregunta de ASK_CHANGE; null si no se ha preguntado
 */
public record ConfirmPrescriptionRequest(String replacedPrescriptionId, String answer) {

}
