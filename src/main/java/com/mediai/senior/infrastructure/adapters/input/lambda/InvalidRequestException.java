package com.mediai.senior.infrastructure.adapters.input.lambda;

/** El celular envió algo que no cumple el contrato. El mensaje nombra el campo, nunca su valor. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
