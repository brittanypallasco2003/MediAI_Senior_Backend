package com.mediai.senior.application.results;

import java.net.URI;

import com.mediai.senior.domain.valueobjects.ProcessStep;

/** @param audioUrl null si no se pudo generar el audio: el texto se muestra igual */
public record SpokenStep(ProcessStep step, URI audioUrl) {

}
