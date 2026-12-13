package com.mediai.senior.domain.enums;

import java.time.LocalTime;

/**
 * Momento del día que la receta menciona en vez de una hora.
 * La hora de referencia solo sirve para saber qué toca ahora: nunca se le dice al usuario.
 */
public enum MealMoment {
    FASTING("en ayunas", 6),
    BEFORE_BREAKFAST("antes del desayuno", 7),
    BREAKFAST("con el desayuno", 7),
    AFTER_BREAKFAST("después del desayuno", 7),
    BEFORE_LUNCH("antes del almuerzo", 12),
    LUNCH("con el almuerzo", 12),
    AFTER_LUNCH("después del almuerzo", 12),
    BEFORE_DINNER("antes de la cena", 19),
    DINNER("con la cena", 19),
    AFTER_DINNER("después de la cena", 19),
    BEDTIME("a la hora de dormir", 21);

    private final String phrase;
    private final LocalTime referenceHour;

    MealMoment(String phrase, int referenceHour) {
        this.phrase = phrase;
        this.referenceHour = LocalTime.of(referenceHour, 0);
    }

    public String phrase() {
        return phrase;
    }

    public LocalTime referenceHour() {
        return referenceHour;
    }
}
