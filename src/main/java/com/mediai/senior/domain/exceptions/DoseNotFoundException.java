package com.mediai.senior.domain.exceptions;

import java.time.LocalDateTime;

/** La medicina no tiene una toma programada a esa hora, o todavía no se puede marcar. */
public class DoseNotFoundException extends RuntimeException {

    public DoseNotFoundException(String medicineId, LocalDateTime dateTime) {
        super("La medicina " + medicineId + " no tiene una toma para marcar el " + dateTime);
    }
}
