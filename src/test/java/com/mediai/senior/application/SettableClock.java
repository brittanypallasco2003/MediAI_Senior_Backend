package com.mediai.senior.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Reloj de Bogotá que las pruebas mueven a la hora que necesitan. */
public final class SettableClock extends Clock {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    private LocalDateTime now;

    public SettableClock(LocalDateTime now) {
        this.now = now;
    }

    public void set(LocalDateTime newNow) {
        now = newNow;
    }

    @Override
    public ZoneId getZone() {
        return BOGOTA;
    }

    /** El mismo instante visto desde otra zona; no sigue los cambios posteriores de este reloj. */
    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(instant(), zone);
    }

    @Override
    public Instant instant() {
        return now.atZone(BOGOTA).toInstant();
    }
}
