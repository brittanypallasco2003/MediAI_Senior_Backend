package com.mediai.senior.application.services;

import java.util.UUID;

import com.mediai.senior.application.ports.input.RequestPhotoUploadUseCase;
import com.mediai.senior.application.ports.output.StoragePort;
import com.mediai.senior.application.results.PhotoUpload;

public final class RequestPhotoUploadService implements RequestPhotoUploadUseCase {

    private final StoragePort storage;

    public RequestPhotoUploadService(StoragePort storage) {
        this.storage = storage;
    }

    @Override
    public PhotoUpload execute(String userId) {
        String prescriptionId = UUID.randomUUID().toString();
        return new PhotoUpload(prescriptionId, storage.photoUploadUrl(userId, prescriptionId));
    }
}
