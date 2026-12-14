package com.mediai.senior.infrastructure.adapters.output.s3;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.mediai.senior.domain.exceptions.InvalidPhotoException;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3StorageTest {

    private final FakeS3 s3 = new FakeS3();
    private final S3Storage storage = new S3Storage(s3, S3Presigner.builder()
            .region(Region.US_EAST_2)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("clave", "secreto")))
            .build(), "bucket");

    @Test
    void theUploadUrlOnlyServesForThatPhotoAndForFiveMinutes() {
        URI url = storage.photoUploadUrl("user-1", "rx-1");

        assertEquals("bucket.s3.us-east-2.amazonaws.com", url.getHost());
        assertEquals("/fotos/user-1/rx-1.jpg", url.getPath());
        assertTrue(url.getQuery().contains("X-Amz-Expires=300"), url.getQuery());
        assertTrue(url.getQuery().contains("content-type"), "El tipo de archivo debe ir firmado");
    }

    /** El SDK puede firmar la suma de un cuerpo vacío, y entonces S3 rechazaría cualquier foto. */
    @Test
    void theUploadUrlDoesNotFixAChecksum() {
        String query = storage.photoUploadUrl("user-1", "rx-1").getQuery().toLowerCase();

        assertFalse(query.contains("checksum"), query);
        assertFalse(query.contains("crc32"), query);
    }

    @Test
    void findsOnlyThePhotoOfThatUser() {
        s3.objects.put("fotos/user-1/rx-1.jpg", new byte[] { 1, 2 });

        assertArrayEquals(new byte[] { 1, 2 }, storage.findPhoto("user-1", "rx-1").orElseThrow());
        assertTrue(storage.findPhoto("user-2", "rx-1").isEmpty());
    }

    @Test
    void rejectsAPhotoThatBedrockWouldNotAccept() {
        s3.objects.put("fotos/user-1/rx-1.jpg", new byte[S3Storage.MAX_PHOTO_BYTES + 1]);

        assertThrows(InvalidPhotoException.class, () -> storage.findPhoto("user-1", "rx-1"));
    }

    @Test
    void theAudioIsFoundAfterSavingIt() {
        assertTrue(storage.findAudio("abc").isEmpty());

        URI saved = storage.saveAudio("abc", new byte[] { 1 });

        assertEquals("/voz/abc.mp3", saved.getPath());
        assertEquals("/voz/abc.mp3", storage.findAudio("abc").orElseThrow().getPath());
        assertEquals("audio/mpeg", s3.lastType);
    }

    private static final class FakeS3 implements S3Client {

        private final Map<String, byte[]> objects = new HashMap<>();
        private String lastType;

        @Override
        public ResponseInputStream<GetObjectResponse> getObject(GetObjectRequest request) {
            byte[] content = find(request.key());
            return new ResponseInputStream<>(GetObjectResponse.builder().contentLength((long) content.length).build(),
                    AbortableInputStream.create(new ByteArrayInputStream(content)));
        }

        @Override
        public HeadObjectResponse headObject(HeadObjectRequest request) {
            find(request.key());
            return HeadObjectResponse.builder().build();
        }

        @Override
        public PutObjectResponse putObject(PutObjectRequest request, RequestBody body) {
            lastType = request.contentType();
            objects.put(request.key(), new byte[] { 1 });
            return PutObjectResponse.builder().build();
        }

        private byte[] find(String key) {
            byte[] content = objects.get(key);
            if (content == null)
                throw NoSuchKeyException.builder().build();
            return content;
        }

        @Override
        public String serviceName() {
            return "s3";
        }

        @Override
        public void close() {
        }
    }
}
