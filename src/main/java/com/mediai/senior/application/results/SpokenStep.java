package com.mediai.senior.application.results;

import java.net.URI;

import com.mediai.senior.domain.valueobjects.ProcessStep;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

/**
 * @param nextDose próxima toma sin marcar; null si no tiene hora fija o si ya no le quedan
 * @param audioUrl null si no se pudo generar el audio: el texto se muestra igual
 */
public record SpokenStep(ProcessStep step, ScheduledDose nextDose, URI audioUrl) {

}
