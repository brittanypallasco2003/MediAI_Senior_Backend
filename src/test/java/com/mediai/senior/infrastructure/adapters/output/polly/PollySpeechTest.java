package com.mediai.senior.infrastructure.adapters.output.polly;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.ByteArrayInputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.domain.enums.SpeechSpeed;

import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.polly.PollyClient;
import software.amazon.awssdk.services.polly.model.SynthesizeSpeechRequest;
import software.amazon.awssdk.services.polly.model.SynthesizeSpeechResponse;

class PollySpeechTest {

    @Test
    void asksForTheConfiguredVoiceInMp3() {
        FakePolly polly = new FakePolly();

        byte[] audio = new PollySpeech(polly, "Mia", "standard").synthesize(List.of("Hola."), SpeechSpeed.NORMAL);

        assertArrayEquals(new byte[] { 7 }, audio);
        assertEquals("Mia", polly.request.voiceIdAsString());
        assertEquals("standard", polly.request.engineAsString());
        assertEquals("mp3", polly.request.outputFormatAsString());
        assertEquals("ssml", polly.request.textTypeAsString());
    }

    @Test
    void theSlowSpeedSlowsTheVoiceDown() {
        assertEquals("<speak><prosody rate=\"slow\"><s>Uno.</s><break time=\"400ms\"/>"
                + "<s>Dos.</s><break time=\"400ms\"/></prosody></speak>",
                PollySpeech.ssml(List.of("Uno.", "Dos."), SpeechSpeed.SLOW));
        assertNotEquals(PollySpeech.ssml(List.of("Uno."), SpeechSpeed.SLOW),
                PollySpeech.ssml(List.of("Uno."), SpeechSpeed.NORMAL));
    }

    @Test
    void theTextOfThePrescriptionCannotBreakTheSsml() {
        assertEquals("<speak><prosody rate=\"medium\"><s>A &amp; B &lt;2 &gt;1 C</s><break time=\"400ms\"/>"
                + "</prosody></speak>", PollySpeech.ssml(List.of("A & B <2 >1\nC"), SpeechSpeed.NORMAL));
    }

    private static final class FakePolly implements PollyClient {

        private SynthesizeSpeechRequest request;

        @Override
        public ResponseBytes<SynthesizeSpeechResponse> synthesizeSpeechAsBytes(SynthesizeSpeechRequest newRequest) {
            request = newRequest;
            return ResponseBytes.fromInputStream(SynthesizeSpeechResponse.builder().build(),
                    new ByteArrayInputStream(new byte[] { 7 }));
        }

        @Override
        public String serviceName() {
            return "polly";
        }

        @Override
        public void close() {
        }
    }
}
