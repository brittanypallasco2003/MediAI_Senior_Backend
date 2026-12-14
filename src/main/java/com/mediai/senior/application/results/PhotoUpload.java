package com.mediai.senior.application.results;

import java.net.URI;

/** @param prescriptionId identifica la foto y, después de leerla, la receta */
public record PhotoUpload(String prescriptionId, URI uploadUrl) {

}
