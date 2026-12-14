package com.mediai.senior.application.ports.input;

import com.mediai.senior.application.results.DoseHistory;

public interface FindDosesUseCase {

    /// Lo que dura una toma guardada en la tabla: pedir más días no devolvería nada.
    int MAX_DAYS = 30;

    /** @param days cuántos días hacia atrás, contando hoy */
    DoseHistory execute(String userId, int days);
}
