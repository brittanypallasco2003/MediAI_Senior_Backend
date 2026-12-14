package com.mediai.senior.domain.exceptions;

import com.mediai.senior.domain.enums.StatusEnum;

public class InvalidPrescriptionStateException extends RuntimeException {

    public InvalidPrescriptionStateException(StatusEnum status) {
        super("La receta no se puede confirmar en estado " + status);
    }
}
