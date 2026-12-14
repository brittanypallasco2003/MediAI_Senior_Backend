package com.mediai.senior.infrastructure.adapters.output.polly;

import java.util.List;
import java.util.stream.Collectors;

import com.mediai.senior.application.ports.output.SpeechPort;
import com.mediai.senior.domain.enums.SpeechSpeed;

import software.amazon.awssdk.services.polly.PollyClient;
import software.amazon.awssdk.services.polly.model.OutputFormat;
import software.amazon.awssdk.services.polly.model.TextType;

public final class PollySpeech implements SpeechPort {

    /** Cambiarla cuando cambie el SSML, para no reutilizar audios con el formato anterior. */
    private static final String SSML_VERSION = "1";

    private final PollyClient polly;
    private final String voice;
    private final String engine;

    public PollySpeech(PollyClient polly, String voice, String engine) {
        this.polly = polly;
        this.voice = voice;
        this.engine = engine;
    }

    @Override
    public byte[] synthesize(List<String> phrases, SpeechSpeed speed) {
        return polly.synthesizeSpeechAsBytes(request -> request
                .engine(engine)
                .voiceId(voice)
                .outputFormat(OutputFormat.MP3)
                .textType(TextType.SSML)
                .text(ssml(phrases, speed)))
                .asByteArray();
    }

    @Override
    public String voiceId() {
        return voice + "/" + engine + "/" + SSML_VERSION;
    }

    /** Una pausa después de cada frase da tiempo de entender un dato antes del siguiente. */
    static String ssml(List<String> phrases, SpeechSpeed speed) {
        String rate = switch (speed) {
            case NORMAL -> "medium";
            case SLOW -> "slow";
        };
        return phrases.stream()
                .map(phrase -> "<s>" + escape(phrase) + "</s><break time=\"400ms\"/>")
                .collect(Collectors.joining("", "<speak><prosody rate=\"" + rate + "\">", "</prosody></speak>"));
    }

    /** Las frases traen texto de la receta: un "&" o un "<" sin escapar dejaría la frase sin voz. */
    private static String escape(String text) {
        return text.replaceAll("\\p{Cntrl}", " ")
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
