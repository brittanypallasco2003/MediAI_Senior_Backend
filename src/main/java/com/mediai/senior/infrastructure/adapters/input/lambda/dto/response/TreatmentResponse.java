package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.util.List;

import com.mediai.senior.application.results.SpokenStep;

public record TreatmentResponse(List<TreatmentStepResponse> steps) {

    public static TreatmentResponse of(List<SpokenStep> steps) {
        return new TreatmentResponse(steps.stream().map(TreatmentStepResponse::of).toList());
    }
}
