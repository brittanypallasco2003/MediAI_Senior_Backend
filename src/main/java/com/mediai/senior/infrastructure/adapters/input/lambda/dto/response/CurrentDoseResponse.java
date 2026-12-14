package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.util.List;

import com.mediai.senior.application.results.CurrentDose;

public record CurrentDoseResponse(List<DoseResponse> doses, MessageResponse message) {

    public static CurrentDoseResponse of(CurrentDose current) {
        return new CurrentDoseResponse(current.due().stream().map(DoseResponse::of).toList(),
                MessageResponse.of(current.message()));
    }
}
