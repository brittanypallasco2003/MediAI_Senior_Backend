package com.mediai.senior.application.ports.input;

import java.time.LocalDateTime;

public interface RegisterDoseUseCase {

    /** @param scheduledAt fecha y hora programadas de la toma, no el momento en que se marca */
    void execute(String userId, String medicineId, LocalDateTime scheduledAt);
}
