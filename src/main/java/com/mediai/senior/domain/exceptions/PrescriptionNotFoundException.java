package com.mediai.senior.domain.exceptions;

/// No existe, venció sin confirmarse o es de otra persona: la respuesta no revela cuál.
public class PrescriptionNotFoundException extends RuntimeException {

    public PrescriptionNotFoundException(String prescriptionId) {
        super("No se encontró la receta " + prescriptionId);
    }
}
