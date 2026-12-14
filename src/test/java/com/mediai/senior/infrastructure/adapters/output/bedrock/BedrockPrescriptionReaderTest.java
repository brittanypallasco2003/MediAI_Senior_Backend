package com.mediai.senior.infrastructure.adapters.output.bedrock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.exceptions.InvalidPhotoException;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.valueobjects.ReadingResult;
import com.mediai.senior.domain.valueobjects.ReadingResult.IllegibleReason;
import com.sun.net.httpserver.HttpServer;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.retry.AwsRetryStrategy;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.BedrockRuntimeException;

/** El cliente real de Bedrock contra un servidor local que responde como Bedrock. */
class BedrockPrescriptionReaderTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0 };

    private static final String LOSARTAN = medicine("HIGH", "1 tableta", "HIGH", "HIGH");

    private HttpServer server;
    private BedrockPrescriptionReader reader;
    private int status = 200;
    private String errorType;
    private String answer;
    private String path;
    private JsonNode request;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            path = exchange.getRequestURI().getPath();
            request = JSON.readTree(exchange.getRequestBody());
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            if (errorType != null)
                exchange.getResponseHeaders().add("x-amzn-ErrorType", errorType);
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        reader = new BedrockPrescriptionReader(BedrockRuntimeClient.builder()
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("clave", "secreto")))
                .region(Region.US_EAST_2)
                .endpointOverride(URI.create("http://127.0.0.1:" + server.getAddress().getPort()))
                .httpClient(UrlConnectionHttpClient.create())
                .overrideConfiguration(config -> config.retryStrategy(AwsRetryStrategy.doNotRetry()))
                .build(), "us.amazon.nova-pro-v1:0", "guardrail-1", "3");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsThePhotoWithTheGuardrailAndTheSchema() {
        answer = message("tool_use", transcript("LEGIBLE", LOSARTAN));
        reader.read(JPEG);

        assertEquals("/model/us.amazon.nova-pro-v1:0/converse", path);
        assertEquals("guardrail-1", request.at("/guardrailConfig/guardrailIdentifier").asText());
        assertEquals("3", request.at("/guardrailConfig/guardrailVersion").asText());
        assertEquals(0, request.at("/inferenceConfig/temperature").asInt(-1));
        String tool = request.at("/toolConfig/tools/0/toolSpec/name").asText();
        assertEquals("registrar_receta", tool);
        assertEquals(tool, request.at("/toolConfig/toolChoice/tool/name").asText(), "No puede responder otra cosa");
        JsonNode image = request.at("/messages/0/content/0/image");
        assertEquals("jpeg", image.get("format").asText());
        assertEquals("/9j/AA==", image.at("/source/bytes").asText());
    }

    /** Un campo que falte en el esquema nunca se pediría, y la receta perdería ese dato sin avisar. */
    @Test
    void theSchemaAsksForEveryFieldOfTheTranscript() {
        answer = message("tool_use", transcript("LEGIBLE", LOSARTAN));
        reader.read(JPEG);

        assertSchemaMatches(PrescriptionTranscript.class, request.at("/toolConfig/tools/0/toolSpec/inputSchema/json"));
    }

    @Test
    void turnsTheAnswerIntoMedicines() {
        answer = message("tool_use", transcript("LEGIBLE", LOSARTAN));

        ReadingResult result = reader.read(JPEG);

        assertTrue(result.isLegible());
        Medicine medicine = result.medicines().getFirst().toMedicine("id");
        assertEquals("Losartán 50 mg", medicine.name());
        assertEquals("1 tableta", medicine.dose());
        assertEquals(MedicineForm.PILL, medicine.form());
        assertEquals(8, medicine.waitingTimeHours());
        assertNull(medicine.timesPerDay(), "0 significa que no está escrito");
        assertNull(medicine.durationDays());
        assertEquals(List.of(MealMoment.BREAKFAST), medicine.mealMoments());
        assertEquals("cada 8 horas", medicine.originalText());
        assertNull(medicine.instructions());
        assertFalse(medicine.hasUnreadableDetails());
    }

    @Test
    void aDoubtfulDoseMakesTheWholePhotoIllegible() {
        answer = message("tool_use", transcript("LEGIBLE", LOSARTAN + "," + medicine("HIGH", "7", "LOW", "HIGH")));

        assertIllegible(IllegibleReason.UNCLEAR);
    }

    @Test
    void aPhotoThatCutsTheTextIsIncomplete() {
        answer = message("tool_use", transcript("LEGIBLE", LOSARTAN).replace("false,\"med", "true,\"med"));

        assertIllegible(IllegibleReason.INCOMPLETE);
    }

    /** Errores que el modelo cometió de verdad, marcados con confianza alta. */
    @Test
    void anAnswerThatContradictsTheWrittenLinesIsIllegible() {
        for (String lines : List.of("cada 12 horas con el desayuno", "cada 8 horas con el desayuno y con la cena",
                "cada 8 horas", "3 veces al día con el desayuno", "")) {
            answer = message("tool_use", transcript("LEGIBLE",
                    LOSARTAN.replace("Losartán 50 mg. Tomar 1 tableta cada 8 horas con el desayuno. VO", lines)));
            assertIllegible(IllegibleReason.UNCLEAR);
        }
    }

    @Test
    void aDoseThatIsNotWrittenIsNotInvented() {
        answer = message("tool_use", transcript("LEGIBLE", LOSARTAN.replace("Tomar 1 tableta cada", "Cada")));

        ReadingResult result = reader.read(JPEG);
        assertTrue(result.isLegible());
        assertNull(result.medicines().getFirst().toMedicine("id").dose());
    }

    @Test
    void calculatesTheDaysAndNoticesWhenItIsOnlyForASymptom() {
        answer = message("tool_use", transcript("LEGIBLE", LOSARTAN
                .replace("con el desayuno. VO\"", "con el desayuno si hay dolor, por 1 semana\"")
                .replace("{\"text\":\"\",\"valueConfidence\":\"ABSENT\"}",
                        "{\"text\":\"por 1 semana\",\"valueConfidence\":\"HIGH\"}")));

        Medicine medicine = reader.read(JPEG).medicines().getFirst().toMedicine("id");
        assertEquals(7, medicine.durationDays());
        assertTrue(medicine.asNeeded());
        assertEquals("cada 8 horas si hay dolor", medicine.originalText(), "La frase no puede perder la condición");
    }

    @Test
    void keepsTheReasonOfAnIllegiblePhoto() {
        answer = message("tool_use", transcript("BLURRY", ""));
        assertIllegible(IllegibleReason.BLURRY);

        answer = message("tool_use", transcript("DARK", LOSARTAN));
        assertIllegible(IllegibleReason.DARK);
    }

    @Test
    void aBlockedOrACutAnswerIsIllegible() {
        answer = message("guardrail_intervened", transcript("LEGIBLE", LOSARTAN));
        assertIllegible(IllegibleReason.UNCLEAR);

        // Aunque el JSON esté completo: pudo faltar una medicina.
        answer = message("max_tokens", transcript("LEGIBLE", LOSARTAN));
        assertIllegible(IllegibleReason.UNCLEAR);
    }

    @Test
    void anAnswerOutsideTheSchemaIsIllegible() {
        answer = message("tool_use", "{\"imageQuality\":\"LEGIBLE\",\"medicines\":\"Losartán\"}");
        assertIllegible(IllegibleReason.UNCLEAR);

        answer = message("tool_use", "{}");
        assertIllegible(IllegibleReason.UNCLEAR);

        answer = "{\"output\":{\"message\":{\"role\":\"assistant\",\"content\":[{\"text\":\"No puedo\"}]}},"
                + "\"stopReason\":\"tool_use\"}";
        assertIllegible(IllegibleReason.UNCLEAR);
    }

    @Test
    void anAnswerTheModelCouldNotFinishIsIllegible() {
        status = 424;
        errorType = "ModelErrorException";
        answer = "{\"message\":\"Model produced invalid sequence as part of ToolUse\"}";

        assertIllegible(IllegibleReason.UNCLEAR);
    }

    @Test
    void aBedrockFailureDoesNotBlameThePhoto() {
        status = 429;
        errorType = "ThrottlingException";
        answer = "{\"message\":\"Too many requests\"}";

        assertThrows(BedrockRuntimeException.class, () -> reader.read(JPEG));
    }

    @Test
    void aFileThatIsNotAPhotoIsNotSent() {
        assertThrows(InvalidPhotoException.class, () -> reader.read("%PDF-1.7".getBytes(StandardCharsets.UTF_8)));
        assertThrows(InvalidPhotoException.class, () -> reader.read(new byte[0]));
        assertNull(request);
    }

    private void assertIllegible(IllegibleReason reason) {
        ReadingResult result = reader.read(JPEG);
        assertEquals(reason, result.reason());
        assertEquals(List.of(), result.medicines());
    }

    private static String transcript(String photo, String medicines) {
        return "{\"imageQuality\":\"" + photo + "\",\"cutAtTheEdge\":false,\"medicines\":[" + medicines + "]}";
    }

    private static String medicine(String nameConfidence, String dose, String doseConfidence,
            String frequencyConfidence) {
        return """
                {"lines":"Losartán 50 mg. Tomar 1 tableta cada 8 horas con el desayuno. VO",
                 "name":{"value":"Losartán 50 mg","valueConfidence":"%s"},
                 "dose":{"value":"%s","valueConfidence":"%s"},
                 "route":{"value":"VO","valueConfidence":"HIGH"},
                 "form":{"value":"PILL","valueConfidence":"HIGH"},
                 "frequency":{"text":"cada 8 horas","everyHours":8,"timesPerDay":0,"mealMoments":["BREAKFAST"],
                              "asNeeded":false,"valueConfidence":"%s"},
                 "duration":{"text":"","valueConfidence":"ABSENT"},
                 "instructions":{"value":"","valueConfidence":"ABSENT"}}"""
                .formatted(nameConfidence, dose, doseConfidence, frequencyConfidence);
    }

    private static void assertSchemaMatches(Type type, JsonNode schema) {
        if (type instanceof ParameterizedType list) {
            assertEquals("array", schema.get("type").asText());
            assertSchemaMatches(list.getActualTypeArguments()[0], schema.get("items"));
        } else if (type instanceof Class<?> record && record.isRecord()) {
            List<String> fields = new ArrayList<>();
            for (RecordComponent component : record.getRecordComponents()) {
                fields.add(component.getName());
                assertSchemaMatches(component.getGenericType(), schema.at("/properties/" + component.getName()));
            }
            assertEquals(fields, JSON.convertValue(schema.get("required"), List.class));
        } else if (type instanceof Class<?> options && options.isEnum()) {
            assertEquals(options.getEnumConstants().length, schema.get("enum").size());
        } else {
            assertTrue(schema.hasNonNull("type"), type + " no está en el esquema");
        }
    }

    private static String message(String stopReason, String input) {
        return """
                {"output":{"message":{"role":"assistant","content":[
                   {"toolUse":{"toolUseId":"1","name":"registrar_receta","input":%s}}]}},
                 "stopReason":"%s","usage":{"inputTokens":1,"outputTokens":1,"totalTokens":2}}"""
                .formatted(input, stopReason);
    }
}
