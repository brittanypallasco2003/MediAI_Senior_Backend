package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import com.mediai.senior.application.results.PrescriptionConfirmation;

public record PrescriptionConfirmationResponse(PrescriptionConfirmation.Outcome outcome, MessageResponse message) {

    public static PrescriptionConfirmationResponse of(PrescriptionConfirmation confirmation) {
        return new PrescriptionConfirmationResponse(confirmation.outcome(),
                MessageResponse.of(confirmation.message()));
    }
}
