package com.mediai.senior.application.ports.input;

import com.mediai.senior.domain.models.Prescription;

public interface FindPrescriptionUseCase {
    Prescription execute(String userId, String key);
}
