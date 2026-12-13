package com.mediai.senior.application.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.mediai.senior.application.InMemoryStorage;
import com.mediai.senior.application.results.PhotoUpload;

class RequestPhotoUploadServiceTest {

    private final RequestPhotoUploadService service = new RequestPhotoUploadService(new InMemoryStorage());

    @Test
    void eachPhotoHasItsOwnIdInsideTheUserFolder() {
        PhotoUpload first = service.execute("user-1");

        assertEquals(first.prescriptionId(), UUID.fromString(first.prescriptionId()).toString());
        assertEquals("/user-1/" + first.prescriptionId(), first.uploadUrl().getPath());
        assertNotEquals(first.prescriptionId(), service.execute("user-1").prescriptionId());
    }
}
