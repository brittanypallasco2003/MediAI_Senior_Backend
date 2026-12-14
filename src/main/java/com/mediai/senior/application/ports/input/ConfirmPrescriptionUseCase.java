package com.mediai.senior.application.ports.input;

import com.mediai.senior.application.results.PrescriptionConfirmation;

public interface ConfirmPrescriptionUseCase {

    /**
     * @param replacedPrescriptionId receta que se cambia por esta, o null si solo se agrega
     * @param answer                 respuesta a la pregunta de ASK_CHANGE; la primera vez, NOT_ASKED
     */
    PrescriptionConfirmation execute(String userId, String prescriptionId, String replacedPrescriptionId,
            ChangeAnswer answer);

    enum ChangeAnswer {
        NOT_ASKED,
        YES,
        NO,
    }
}
