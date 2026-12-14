package com.mediai.senior.infrastructure.adapters.output.bedrock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.mediai.senior.domain.valueobjects.ReadingResult;

import software.amazon.awssdk.core.SdkRequest;
import software.amazon.awssdk.core.interceptor.Context;
import software.amazon.awssdk.core.interceptor.ExecutionAttributes;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseRequest;
import software.amazon.awssdk.services.bedrockruntime.model.GuardrailConfiguration;

/**
 * Lee con el modelo real las fotos de una carpeta y muestra el resultado, para revisarlo a mano.
 * Usa la cuenta de AWS y tiene costo: no corre salvo que se pida. Solo con recetas ficticias.
 *
 * MEDIAI_FOTOS=/ruta AWS_PROFILE=perfil ./gradlew test --tests '*LiveReadingTest' -i
 */
@EnabledIfEnvironmentVariable(named = "MEDIAI_FOTOS", matches = ".+")
class LiveReadingTest {

    @Test
    void readsEveryPhoto() throws IOException {
        String model = System.getenv().getOrDefault("MEDIAI_MODELO", "us.amazon.nova-pro-v1:0");
        List<Path> photos;
        try (Stream<Path> files = Files.list(Path.of(System.getenv("MEDIAI_FOTOS")))) {
            photos = files.filter(file -> file.toString().matches("(?i).*\\.(jpe?g|png|webp)")).sorted().toList();
        }
        try (BedrockRuntimeClient bedrock = BedrockRuntimeClient.builder()
                .region(Region.US_EAST_2)
                .httpClient(UrlConnectionHttpClient.builder().socketTimeout(Duration.ofSeconds(30)).build())
                .overrideConfiguration(config -> config.addExecutionInterceptor(new WithoutGuardrail()))
                .build()) {
            var reader = new BedrockPrescriptionReader(bedrock, model, "ninguno", "1");
            for (Path photo : photos) {
                long start = System.nanoTime();
                ReadingResult result = reader.read(Files.readAllBytes(photo));
                System.out.printf("%n== %s (%.1f s): %s%n", photo.getFileName(), (System.nanoTime() - start) / 1e9,
                        result.isLegible() ? "LEGIBLE" : "ILEGIBLE " + result.reason());
                result.medicines().forEach(medicine -> System.out.println("   " + medicine));
            }
        }
    }

    /** El guardrail se crea al desplegar: aquí se prueba solo la lectura. */
    private static final class WithoutGuardrail implements ExecutionInterceptor {

        @Override
        public SdkRequest modifyRequest(Context.ModifyRequest context, ExecutionAttributes attributes) {
            return ((ConverseRequest) context.request()).toBuilder()
                    .guardrailConfig((GuardrailConfiguration) null)
                    .build();
        }
    }
}
