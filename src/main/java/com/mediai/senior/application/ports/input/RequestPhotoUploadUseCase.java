package com.mediai.senior.application.ports.input;

import com.mediai.senior.application.results.PhotoUpload;

public interface RequestPhotoUploadUseCase {

    PhotoUpload execute(String userId);
}
