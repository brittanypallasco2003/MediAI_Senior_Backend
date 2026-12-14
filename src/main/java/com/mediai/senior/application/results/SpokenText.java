package com.mediai.senior.application.results;

import java.net.URI;
import java.util.List;

/** @param audioUrl null si no se pudo generar el audio: el texto se muestra igual */
public record SpokenText(List<String> phrases, URI audioUrl) {

}
