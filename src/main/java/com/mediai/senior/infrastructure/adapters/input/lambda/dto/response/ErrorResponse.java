package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

/** @param error código fijo para el frontend; el texto de message puede cambiar */
public record ErrorResponse(String error, String message) {

}
