package com.mediai.senior.infrastructure.adapters.input.lambda;

import static com.mediai.senior.application.TestApp.USER;
import static com.mediai.senior.application.TestApp.at;
import static com.mediai.senior.application.TestApp.every;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mediai.senior.application.TestApp;
import com.mediai.senior.domain.exceptions.InvalidPhotoException;
import com.mediai.senior.domain.valueobjects.ReadingResult;
import com.mediai.senior.domain.valueobjects.ReadingResult.IllegibleReason;
import com.mediai.senior.infrastructure.config.UseCases;

class HandlerTest {

    private static final String RX = "11111111-1111-4111-8111-111111111111";
    private static final String OTHER_RX = "22222222-2222-4222-8222-222222222222";

    private final TestApp app = new TestApp();
    private final Handler handler = new Handler(app::useCasesIn);

    @Test
    void theWholeFlowFromThePhotoToTheDose() throws IOException {
        APIGatewayV2HTTPResponse upload = call("GET /prescriptions/upload-url", null);
        assertEquals(200, upload.getStatusCode());
        String id = json(upload).get("recetaId").asText();
        assertTrue(json(upload).get("urlSubida").asText().endsWith("/" + USER + "/" + id));

        app.storage.uploadPhoto(USER, id);
        app.reader.willRead(new ReadingResult(List.of(every(8, "Losartán")), null));
        JsonNode reading = json(read(id, "{\"intento\":1}"));
        assertEquals("LEGIBLE", reading.get("resultado").asText());
        assertEquals("Encontré una medicina: Losartán.", reading.at("/mensaje/frases/0").asText());
        assertTrue(reading.at("/mensaje/audio").asText().startsWith("https://"));

        app.clock.set(at(14, 13, 30));
        JsonNode confirmation = json(confirm(id, null));
        assertEquals("CONFIRMED", confirmation.get("resultado").asText());

        JsonNode step = json(call("GET /medicines", null)).at("/pasos/0");
        assertEquals(1, step.get("paso").asInt());
        assertEquals(1, step.get("total").asInt());
        assertEquals(id, step.get("recetaId").asText());
        assertEquals("PILL", step.get("forma").asText());
        assertEquals("[\"06:00:00\",\"14:00:00\",\"22:00:00\"]", step.get("horas").toString());

        JsonNode dose = json(call("GET /doses/current", null)).at("/tomas/0");
        assertEquals("Losartán", dose.get("nombre").asText());
        assertEquals("2026-12-14T14:00:00", dose.get("fechaHora").asText());
        assertTrue(dose.get("momentoComida").isNull());

        String mark = "{\"medicamentoId\":" + dose.get("medicamentoId") + ",\"fechaHora\":" + dose.get("fechaHora")
                + "}";
        APIGatewayV2HTTPResponse marked = call("POST /doses", mark);
        assertEquals(204, marked.getStatusCode());
        assertNull(marked.getBody());
        assertEquals(204, call("POST /doses", mark).getStatusCode(), "Repetir el botón no es un error");
        assertEquals(1, app.doses.all().size());

        JsonNode after = json(call("GET /doses/current", null));
        assertTrue(after.get("tomas").isEmpty());
        assertTrue(after.at("/mensaje/frases/1").asText().contains("10 de la noche"), after.toString());
    }

    @Test
    void asksBeforeChangingADoseAndReceivesTheAnswer() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.read(OTHER_RX, every(8, "Losartán", "2 tab"));

        assertEquals("ASK_CHANGE", json(confirm(OTHER_RX, null)).get("resultado").asText());
        assertEquals("KEPT_CURRENT", json(confirm(OTHER_RX, "{\"respuesta\":\"NO\"}")).get("resultado").asText());
        assertEquals("CONFIRMED", json(confirm(OTHER_RX, "{\"respuesta\":\"SI\"}")).get("resultado").asText());
        assertEquals(400, confirm(OTHER_RX, "{\"respuesta\":\"tal vez\"}").getStatusCode());
    }

    @Test
    void anIllegiblePhotoIsNotAnErrorAndTheSecondOneAsksForHelp() throws IOException {
        app.storage.uploadPhoto(USER, RX);
        app.reader.willRead(ReadingResult.illegible(IllegibleReason.BLURRY));

        assertEquals("RETAKE_PHOTO", json(read(RX, null)).get("resultado").asText());
        assertEquals("ASK_FOR_HELP", json(read(RX, "{\"intento\":2}")).get("resultado").asText());
    }

    @Test
    void theSlowSpeedHasItsOwnAudio() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));

        String normal = json(medicines("normal")).at("/pasos/0/mensaje/audio").asText();
        String slow = json(medicines("slow")).at("/pasos/0/mensaje/audio").asText();

        assertFalse(normal.equals(slow));
        assertEquals(400, medicines("fast").getStatusCode());
    }

    @Test
    void theUserComesOnlyFromTheToken() {
        app.read(RX, every(8, "Losartán"));

        assertEquals(404, handler.handleRequest(event("POST /prescriptions/{id}/confirmation",
                "{\"userId\":\"" + USER + "\"}", "user-2").withPathParameters(Map.of("id", RX)).build(), null).getStatusCode());
        assertEquals(401, handler.handleRequest(APIGatewayV2HTTPEvent.builder()
                .withRouteKey("GET /doses/current").build(), null).getStatusCode());
    }

    @Test
    void rejectsIncompleteRequests() {
        assertEquals(400, read("../otro", null).getStatusCode());
        assertEquals(400, read(RX, "{\"intento\":0}").getStatusCode());
        assertEquals(400, read(RX, "{").getStatusCode());
        assertEquals(400, read(RX, "null").getStatusCode());
        assertEquals(400, confirm("../otro", null).getStatusCode());
        assertEquals(400, confirm(RX, "{\"reemplaza\":\"../otro\"}").getStatusCode());
        assertEquals(400, call("POST /doses", "{\"medicamentoId\":\"" + RX + "\"}").getStatusCode());
        assertEquals(400, call("POST /doses", "{\"medicamentoId\":\"" + RX + "\",\"fechaHora\":\"ayer\"}")
                .getStatusCode());
    }

    @Test
    void mapsWhatWentWrong() throws IOException {
        assertEquals("RECETA_NO_ENCONTRADA", json(read(RX, null)).get("error").asText());
        assertEquals("TOMA_NO_ENCONTRADA", json(call("POST /doses", "{\"medicamentoId\":\"" + RX
                + "\",\"fechaHora\":\"2026-12-14T14:00:00\"}")).get("error").asText());
        assertEquals("RUTA_NO_ENCONTRADA", json(call("GET /hola", null)).get("error").asText());

        assertEquals(422, failingWith(new InvalidPhotoException("pesa demasiado")).getStatusCode());

        APIGatewayV2HTTPResponse failure = failingWith(new IllegalStateException("dato interno"));
        assertEquals(500, failure.getStatusCode());
        assertFalse(failure.getBody().contains("dato interno"));
    }

    @Test
    void eachPersonSeesWhatIsDueAtTheirOwnHour() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.clock.set(at(15, 8, 0)); // En Madrid son las 14:00.

        JsonNode bogota = json(callFrom("America/Bogota", "GET /doses/current", null));
        assertTrue(bogota.get("tomas").isEmpty());
        assertEquals(bogota, json(call("GET /doses/current", null)), "Sin encabezado es la hora de Colombia");

        JsonNode dose = json(callFrom("Europe/Madrid", "GET /doses/current", null)).at("/tomas/0");
        assertEquals("2026-12-15T14:00:00", dose.get("fechaHora").asText());

        String mark = "{\"medicamentoId\":" + dose.get("medicamentoId") + ",\"fechaHora\":" + dose.get("fechaHora")
                + "}";
        assertEquals(404, callFrom("America/Bogota", "POST /doses", mark).getStatusCode());
        assertEquals(204, callFrom("Europe/Madrid", "POST /doses", mark).getStatusCode());
        assertTrue(json(callFrom("Europe/Madrid", "GET /doses/current", null)).get("tomas").isEmpty());
    }

    @Test
    void theDateIsAlsoTheOneWhereThePersonIs() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.clock.set(at(15, 16, 0)); // En Tokio ya son las 6:00 del día 16.

        assertEquals("2026-12-16T06:00:00", json(callFrom("Asia/Tokyo", "GET /doses/current", null))
                .at("/tomas/0/fechaHora").asText());
    }

    @Test
    void theTimeZoneHeaderIgnoresCaseAndRejectsUnknownZones() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.clock.set(at(15, 8, 0));

        for (String name : List.of("X-Time-Zone", "x-time-zone"))
            assertEquals(1, json(handler.handleRequest(event("GET /doses/current", null, USER)
                    .withHeaders(Map.of(name, "Europe/Madrid")).build(), null)).get("tomas").size());
        assertEquals(200, callFrom(" ", "GET /doses/current", null).getStatusCode());

        for (String unknown : List.of("Europe/Macondo", "hora de aquí")) {
            APIGatewayV2HTTPResponse response = callFrom(unknown, "GET /doses/current", null);
            assertEquals(400, response.getStatusCode());
            assertEquals("DATO_NO_VALIDO", json(response).get("error").asText());
        }
    }

    @Test
    void healthDataIsNotCached() {
        assertEquals("no-store", call("GET /doses/current", null).getHeaders().get("Cache-Control"));
    }

    private APIGatewayV2HTTPResponse failingWith(RuntimeException error) {
        return new Handler(zone -> new UseCases(null, null, null, null, userId -> {
            throw error;
        }, null)).handleRequest(event("GET /doses/current", null, USER).build(), null);
    }

    private APIGatewayV2HTTPResponse call(String route, String body) {
        return handler.handleRequest(event(route, body, USER).build(), null);
    }

    private APIGatewayV2HTTPResponse callFrom(String zone, String route, String body) {
        return handler.handleRequest(event(route, body, USER)
                .withHeaders(Map.of("x-time-zone", zone)).build(), null);
    }

    private APIGatewayV2HTTPResponse read(String id, String body) {
        return handler.handleRequest(event("POST /prescriptions/{id}/reading", body, USER)
                .withPathParameters(Map.of("id", id)).build(), null);
    }

    private APIGatewayV2HTTPResponse confirm(String id, String body) {
        return handler.handleRequest(event("POST /prescriptions/{id}/confirmation", body, USER)
                .withPathParameters(Map.of("id", id)).build(), null);
    }

    private APIGatewayV2HTTPResponse medicines(String speed) {
        return handler.handleRequest(event("GET /medicines", null, USER)
                .withQueryStringParameters(Map.of("speed", speed)).build(), null);
    }

    private static APIGatewayV2HTTPEvent.APIGatewayV2HTTPEventBuilder event(String route, String body, String user) {
        return APIGatewayV2HTTPEvent.builder()
                .withRouteKey(route)
                .withBody(body)
                .withRequestContext(APIGatewayV2HTTPEvent.RequestContext.builder()
                        .withAuthorizer(APIGatewayV2HTTPEvent.RequestContext.Authorizer.builder()
                                .withJwt(APIGatewayV2HTTPEvent.RequestContext.Authorizer.JWT.builder()
                                        .withClaims(Map.of("sub", user)).build())
                                .build())
                        .build());
    }

    private static JsonNode json(APIGatewayV2HTTPResponse response) throws IOException {
        return new ObjectMapper().readTree(response.getBody());
    }
}
