package com.mediai.senior.domain.exceptions;

import java.time.LocalDateTime;

/// La medicina no tiene una toma a esa hora, o está fuera del margen para marcarla.
public class DoseNotFoundException extends RuntimeException {

    public DoseNotFoundException(String medicineId, LocalDateTime dateTime) {
        super("La medicina " + medicineId + " no tiene una toma para marcar el " + dateTime);
    }
}
