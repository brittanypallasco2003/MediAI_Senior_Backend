package com.mediai.senior.application.services;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import com.mediai.senior.application.ports.output.SpeechPort;
import com.mediai.senior.application.ports.output.StoragePort;
import com.mediai.senior.application.results.SpokenText;
import com.mediai.senior.domain.enums.SpeechSpeed;

/** Pone voz a las frases. El mismo texto, voz y velocidad reutiliza el audio guardado. */
public final class VoiceService {

    private static final Logger LOG = System.getLogger(VoiceService.class.getName());

    private final SpeechPort speech;
    private final StoragePort storage;

    public VoiceService(SpeechPort speech, StoragePort storage) {
        this.speech = speech;
        this.storage = storage;
    }

    /** Si el audio falla, devuelve el texto solo: es mejor leer la receta que no recibir nada. */
    public SpokenText speak(List<String> phrases, SpeechSpeed speed) {
        try {
            return new SpokenText(phrases, audioUrl(phrases, speed));
        } catch (RuntimeException e) {
            // Las frases contienen datos de salud: no se escriben en el registro.
            LOG.log(Level.WARNING, "No se pudo generar el audio; se responde solo el texto", e);
            return new SpokenText(phrases, null);
        }
    }

    private URI audioUrl(List<String> phrases, SpeechSpeed speed) {
        String audioId = audioId(phrases, speed);
        return storage.findAudio(audioId)
                .orElseGet(() -> storage.saveAudio(audioId, speech.synthesize(phrases, speed)));
    }

    private String audioId(List<String> phrases, SpeechSpeed speed) {
        String content = speech.voiceId() + "\n" + speed + "\n" + String.join("\n", phrases);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Java siempre incluye SHA-256", e);
        }
    }
}
