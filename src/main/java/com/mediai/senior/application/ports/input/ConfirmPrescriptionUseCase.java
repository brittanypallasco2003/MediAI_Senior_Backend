package com.mediai.senior.application.ports.input;

import java.time.LocalDateTime;

import com.mediai.senior.application.results.PrescriptionConfirmation;

public interface ConfirmPrescriptionUseCase {

    /**
     * @param replacedPrescriptionId receta que se cambia por esta, o null si solo se agrega
     * @param answer                 respuesta a la pregunta de ASK_CHANGE; la primera vez, NOT_ASKED
     * @param firstDoseAt            respuesta a la pregunta de ASK_FIRST_DOSE; null si no se ha preguntado
     */
    PrescriptionConfirmation execute(String userId, String prescriptionId, String replacedPrescriptionId,
            ChangeAnswer answer, LocalDateTime firstDoseAt);

    enum ChangeAnswer {
        NOT_ASKED,
        YES,
        NO,
    }
}
