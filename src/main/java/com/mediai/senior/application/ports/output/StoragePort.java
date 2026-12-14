package com.mediai.senior.application.ports.output;

import java.net.URI;
import java.util.Optional;

/** Fotos y audios. Las direcciones que devuelve son temporales. */
public interface StoragePort {

    /** Dirección para que el celular suba la foto directamente. */
    URI photoUploadUrl(String userId, String prescriptionId);

    Optional<byte[]> findPhoto(String userId, String prescriptionId);

    /** Dirección para escuchar el audio, si ya se generó antes. */
    Optional<URI> findAudio(String audioId);

    /** Guarda el MP3 y devuelve la dirección para escucharlo. */
    URI saveAudio(String audioId, byte[] audio);
}
