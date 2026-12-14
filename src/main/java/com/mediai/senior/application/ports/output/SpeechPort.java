package com.mediai.senior.application.ports.output;

import java.util.List;

import com.mediai.senior.domain.enums.SpeechSpeed;

public interface SpeechPort {

    /** Devuelve el MP3 con las frases en orden. */
    byte[] synthesize(List<String> phrases, SpeechSpeed speed);

    /** Identifica la voz y el motor: si cambian, los audios guardados dejan de servir. */
    String voiceId();
}
