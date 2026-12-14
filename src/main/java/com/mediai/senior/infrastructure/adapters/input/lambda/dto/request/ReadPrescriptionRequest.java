package com.mediai.senior.infrastructure.adapters.input.lambda.dto.request;

/** @param attempt número de foto que lleva el usuario; si falta, es la primera */
public record ReadPrescriptionRequest(Integer attempt) {

}
