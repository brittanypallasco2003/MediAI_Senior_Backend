package com.mediai.senior.infrastructure.adapters.output.s3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;

import com.mediai.senior.application.ports.output.StoragePort;
import com.mediai.senior.domain.exceptions.InvalidPhotoException;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

public final class S3Storage implements StoragePort {

    /** El celular debe subir la foto con este mismo tipo, porque va incluido en la firma. */
    static final String PHOTO_TYPE = "image/jpeg";
    static final String AUDIO_TYPE = "audio/mpeg";

    /** En base64 crece un tercio y Bedrock acepta imágenes de hasta 5 MB. */
    static final int MAX_PHOTO_BYTES = 3_500_000;

    private static final Duration UPLOAD_VALIDITY = Duration.ofMinutes(5);
    /** Más larga que la de subida: "Repetir" debe servir mientras la pantalla siga abierta. */
    private static final Duration AUDIO_VALIDITY = Duration.ofHours(1);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    public S3Storage(S3Client s3, S3Presigner presigner, String bucket) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = bucket;
    }

    @Override
    public URI photoUploadUrl(String userId, String prescriptionId) {
        return URI.create(presigner.presignPutObject(presign -> presign
                .signatureDuration(UPLOAD_VALIDITY)
                .putObjectRequest(put -> put.bucket(bucket)
                        .key(photoKey(userId, prescriptionId))
                        .contentType(PHOTO_TYPE)))
                .url().toString());
    }

    @Override
    public Optional<byte[]> findPhoto(String userId, String prescriptionId) {
        String key = photoKey(userId, prescriptionId);
        try (ResponseInputStream<GetObjectResponse> photo = s3.getObject(get -> get.bucket(bucket).key(key))) {
            // La URL firmada no limita el tamaño: se comprueba antes de descargarla a memoria.
            if (photo.response().contentLength() > MAX_PHOTO_BYTES) {
                photo.abort();
                throw new InvalidPhotoException("La foto pesa demasiado");
            }
            return Optional.of(photo.readAllBytes());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Optional<URI> findAudio(String audioId) {
        try {
            s3.headObject(head -> head.bucket(bucket).key(audioKey(audioId)));
            return Optional.of(audioUrl(audioId));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        }
    }

    @Override
    public URI saveAudio(String audioId, byte[] audio) {
        s3.putObject(put -> put.bucket(bucket).key(audioKey(audioId)).contentType(AUDIO_TYPE),
                RequestBody.fromBytes(audio));
        return audioUrl(audioId);
    }

    private URI audioUrl(String audioId) {
        return URI.create(presigner.presignGetObject(presign -> presign
                .signatureDuration(AUDIO_VALIDITY)
                .getObjectRequest(get -> get.bucket(bucket).key(audioKey(audioId))))
                .url().toString());
    }

    /** El usuario sale del token, nunca del cuerpo de la petición: así nadie llega a una foto ajena. */
    private static String photoKey(String userId, String prescriptionId) {
        return "fotos/" + userId + "/" + prescriptionId + ".jpg";
    }

    private static String audioKey(String audioId) {
        return "voz/" + audioId + ".mp3";
    }
}
