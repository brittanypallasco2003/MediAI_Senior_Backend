package com.mediai.senior.application.results;

import java.util.List;

import com.mediai.senior.domain.valueobjects.ScheduledDose;

/** @param due tomas que se pueden marcar ahora; si está vacía, el mensaje anuncia la próxima */
public record CurrentDose(List<ScheduledDose> due, SpokenText message) {

}
