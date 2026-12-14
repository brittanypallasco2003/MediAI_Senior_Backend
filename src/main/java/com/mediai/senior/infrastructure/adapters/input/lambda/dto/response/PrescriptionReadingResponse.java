package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import com.mediai.senior.application.results.PrescriptionReading;

public record PrescriptionReadingResponse(PrescriptionReading.Outcome outcome, MessageResponse message) {

    public static PrescriptionReadingResponse of(PrescriptionReading reading) {
        return new PrescriptionReadingResponse(reading.outcome(), MessageResponse.of(reading.message()));
    }
}
