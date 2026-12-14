package com.mediai.senior.domain.exceptions;

import java.time.LocalDateTime;

/// La primera toma está muy lejos de ahora: casi siempre es un error de fecha o de zona horaria.
public class InvalidFirstDoseException extends RuntimeException {

    public InvalidFirstDoseException(LocalDateTime firstDose) {
        super("Primera toma fuera de rango: " + firstDose);
    }
}
