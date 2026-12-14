package com.mediai.senior.application.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.application.FakeSpeech;
import com.mediai.senior.application.InMemoryStorage;
import com.mediai.senior.application.results.SpokenText;
import com.mediai.senior.domain.enums.SpeechSpeed;

class VoiceServiceTest {

    private static final List<String> PHRASES = List.of("Tome una pastilla de Losartán.", "A las 6 de la mañana.");

    private final FakeSpeech speech = new FakeSpeech();
    private final VoiceService voice = new VoiceService(speech, new InMemoryStorage());

    @Test
    void repeatingDoesNotGenerateTheAudioAgain() {
        SpokenText first = voice.speak(PHRASES, SpeechSpeed.NORMAL);

        assertEquals(first, voice.speak(PHRASES, SpeechSpeed.NORMAL));
        assertNotNull(first.audioUrl());
        assertEquals(1, speech.calls());
    }

    @Test
    void anotherTextSpeedOrVoiceIsAnotherAudio() {
        voice.speak(PHRASES, SpeechSpeed.NORMAL);
        voice.speak(PHRASES.reversed(), SpeechSpeed.NORMAL);
        voice.speak(PHRASES, SpeechSpeed.SLOW);
        speech.changeVoice("Lupe");
        voice.speak(PHRASES, SpeechSpeed.NORMAL);

        assertEquals(4, speech.calls());
    }

    @Test
    void ifTheVoiceFailsTheTextIsStillReturned() {
        speech.fail();

        SpokenText spoken = voice.speak(PHRASES, SpeechSpeed.NORMAL);

        assertEquals(PHRASES, spoken.phrases());
        assertNull(spoken.audioUrl());
    }
}
