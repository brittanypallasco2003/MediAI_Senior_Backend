package com.mediai.senior.application.results;

/** Si la foto no es legible, el mensaje no incluye ningún dato de la receta. */
public record PrescriptionReading(Outcome outcome, SpokenText message) {

    public enum Outcome {
        LEGIBLE,
        RETAKE_PHOTO,
        ASK_FOR_HELP,
    }
}
