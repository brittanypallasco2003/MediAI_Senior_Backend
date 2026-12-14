package com.mediai.senior.application.results;

/** Qué pasó al decir "Sí, es correcto". */
public record PrescriptionConfirmation(Outcome outcome, SpokenText message) {

    public enum Outcome {
        CONFIRMED,
        /** Todo es igual a lo que ya se toma: no se guardó nada. */
        ALREADY_SAVED,
        /** No se guardó nada: falta que el usuario responda la pregunta del mensaje. */
        ASK_CHANGE,
        /** No se guardó nada: falta saber a qué hora es la primera toma. Las demás se cuentan desde ella. */
        ASK_FIRST_DOSE,
        /** El médico no hizo el cambio: sigue lo anterior y solo se agregó lo demás, si había. */
        KEPT_CURRENT,
    }
}
