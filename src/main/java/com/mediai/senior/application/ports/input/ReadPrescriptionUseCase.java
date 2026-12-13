package com.mediai.senior.application.ports.input;

import com.mediai.senior.application.results.PrescriptionReading;

public interface ReadPrescriptionUseCase {

    /** @param attempt número de foto que lleva el usuario, desde 1 */
    PrescriptionReading execute(String userId, String prescriptionId, int attempt);
}
