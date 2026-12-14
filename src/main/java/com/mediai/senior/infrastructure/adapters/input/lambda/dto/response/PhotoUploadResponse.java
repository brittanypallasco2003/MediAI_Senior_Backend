package com.mediai.senior.infrastructure.adapters.input.lambda.dto.response;

import java.net.URI;

import com.mediai.senior.application.results.PhotoUpload;

public record PhotoUploadResponse(String prescriptionId, URI uploadUrl) {

    public static PhotoUploadResponse of(PhotoUpload upload) {
        return new PhotoUploadResponse(upload.prescriptionId(), upload.uploadUrl());
    }
}
