package com.mediai.senior.infrastructure.config;

import com.mediai.senior.application.ports.input.ConfirmPrescriptionUseCase;
import com.mediai.senior.application.ports.input.FindDosesUseCase;
import com.mediai.senior.application.ports.input.FindPrescriptionUseCase;
import com.mediai.senior.application.ports.input.GetCurrentDoseUseCase;
import com.mediai.senior.application.ports.input.ReadPrescriptionUseCase;
import com.mediai.senior.application.ports.input.RegisterDoseUseCase;
import com.mediai.senior.application.ports.input.RequestPhotoUploadUseCase;

/** Lo que la API necesita, ya armado. */
public record UseCases(
        RequestPhotoUploadUseCase requestPhotoUpload,
        ReadPrescriptionUseCase readPrescription,
        ConfirmPrescriptionUseCase confirmPrescription,
        FindPrescriptionUseCase findPrescription,
        GetCurrentDoseUseCase currentDose,
        RegisterDoseUseCase registerDose,
        FindDosesUseCase findDoses) {

}
