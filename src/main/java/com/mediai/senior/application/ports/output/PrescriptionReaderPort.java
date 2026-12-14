package com.mediai.senior.application.ports.output;

import com.mediai.senior.domain.valueobjects.ReadingResult;

public interface PrescriptionReaderPort {

    /** Solo transcribe lo que está escrito en la foto; las horas y las frases las calcula el dominio. */
    ReadingResult read(byte[] photo);
}
