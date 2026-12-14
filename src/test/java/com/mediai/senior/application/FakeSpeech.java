package com.mediai.senior.application;

import java.util.List;

import com.mediai.senior.application.ports.output.SpeechPort;
import com.mediai.senior.domain.enums.SpeechSpeed;

public final class FakeSpeech implements SpeechPort {

    private String voiceId = "Mia";
    private boolean failing;
    private int calls;

    @Override
    public byte[] synthesize(List<String> phrases, SpeechSpeed speed) {
        calls++;
        if (failing)
            throw new IllegalStateException("Polly no responde");
        return new byte[] { 1 };
    }

    @Override
    public String voiceId() {
        return voiceId;
    }

    public void changeVoice(String newVoiceId) {
        voiceId = newVoiceId;
    }

    public void fail() {
        failing = true;
    }

    public int calls() {
        return calls;
    }
}
