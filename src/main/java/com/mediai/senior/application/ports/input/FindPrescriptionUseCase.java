package com.mediai.senior.application.ports.input;

import java.util.List;

import com.mediai.senior.application.results.SpokenStep;
import com.mediai.senior.domain.enums.SpeechSpeed;

public interface FindPrescriptionUseCase {

    /** Un paso por cada medicina vigente hoy, de todas las recetas. */
    List<SpokenStep> execute(String userId, SpeechSpeed speed);
}
