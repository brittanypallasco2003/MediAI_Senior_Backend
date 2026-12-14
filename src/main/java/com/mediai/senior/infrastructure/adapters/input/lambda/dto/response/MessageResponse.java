package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.net.URI;
import java.util.List;

import com.mediai.senior.application.results.SpokenText;

/** @param audioUrl null si no se pudo generar la voz: el texto se muestra igual */
public record MessageResponse(List<String> phrases, URI audioUrl) {

    static MessageResponse of(SpokenText text) {
        return new MessageResponse(text.phrases(), text.audioUrl());
    }
}
