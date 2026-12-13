package com.mediai.senior.infrastructure.adapters.input.lambda.dto;

import java.time.LocalDateTime;

/** Cuerpos JSON que envía el celular. Ninguno trae datos de la receta: solo identificadores. */
public final class Requests {

    private Requests() {
    }

    /** @param intento número de foto que lleva el usuario; si falta, es la primera */
    public record Lectura(Integer intento) {
    }

    /**
     * @param reemplaza receta elegida en "Cambiar esta receta", o null
     * @param respuesta "SI" o "NO" a la pregunta de ASK_CHANGE; null si no se ha preguntado
     */
    public record Confirmacion(String reemplaza, String respuesta) {
    }

    /** @param fechaHora la que entregó GET /doses/current, sin modificarla: va en la hora de la persona */
    public record Toma(String medicamentoId, LocalDateTime fechaHora) {
    }
}
