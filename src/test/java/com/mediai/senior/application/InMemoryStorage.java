package com.mediai.senior.application;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.mediai.senior.application.ports.output.StoragePort;

public final class InMemoryStorage implements StoragePort {

    private final Map<String, byte[]> photos = new HashMap<>();
    private final Map<String, byte[]> audios = new HashMap<>();

    public void uploadPhoto(String userId, String prescriptionId) {
        photos.put(userId + "/" + prescriptionId, new byte[] { 1 });
    }

    @Override
    public URI photoUploadUrl(String userId, String prescriptionId) {
        return URI.create("https://fotos.test/" + userId + "/" + prescriptionId);
    }

    @Override
    public Optional<byte[]> findPhoto(String userId, String prescriptionId) {
        return Optional.ofNullable(photos.get(userId + "/" + prescriptionId));
    }

    @Override
    public Optional<URI> findAudio(String audioId) {
        return audios.containsKey(audioId) ? Optional.of(audioUrl(audioId)) : Optional.empty();
    }

    @Override
    public URI saveAudio(String audioId, byte[] audio) {
        audios.put(audioId, audio);
        return audioUrl(audioId);
    }

    private static URI audioUrl(String audioId) {
        return URI.create("https://voz.test/" + audioId + ".mp3");
    }
}
