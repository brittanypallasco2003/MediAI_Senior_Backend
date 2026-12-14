package com.mediai.senior.infrastructure.adapters.input.lambda;

import static com.mediai.senior.application.TestApp.USER;
import static com.mediai.senior.application.TestApp.at;
import static com.mediai.senior.application.TestApp.every;
import static com.mediai.senior.application.TestApp.timesPerDay;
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
        String id = json(upload).get("prescriptionId").asText();
        assertTrue(json(upload).get("uploadUrl").asText().endsWith("/" + USER + "/" + id));

        app.storage.uploadPhoto(USER, id);
        app.reader.willRead(new ReadingResult(List.of(every(8, "Losartán")), null));
        JsonNode reading = json(read(id, "{\"attempt\":1}"));
        assertEquals("LEGIBLE", reading.get("outcome").asText());
        assertEquals("Encontré una medicina: Losartán.", reading.at("/message/phrases/0").asText());
        assertTrue(reading.at("/message/audioUrl").asText().startsWith("https://"));

        app.clock.set(at(14, 13, 30));
        JsonNode question = json(confirm(id, null));
        assertEquals("ASK_FIRST_DOSE", question.get("outcome").asText());
        assertEquals("¿Cuándo toma la primera dosis de Losartán?", question.at("/message/phrases/0").asText());
        JsonNode confirmation = json(confirm(id, "{\"firstDoseAt\":\"2026-12-14T14:00:00\"}"));
        assertEquals("CONFIRMED", confirmation.get("outcome").asText());

        JsonNode step = json(call("GET /medicines", null)).at("/steps/0");
        assertEquals(1, step.get("stepNumber").asInt());
        assertEquals(1, step.get("totalSteps").asInt());
        assertEquals(id, step.get("prescriptionId").asText());
        assertEquals("PILL", step.get("form").asText());
        assertEquals("[\"06:00:00\",\"14:00:00\",\"22:00:00\"]", step.get("hours").toString());
        assertEquals("cada 8 horas", step.get("frequency").asText());
        assertEquals("{\"dateTime\":\"2026-12-14T14:00:00\",\"mealMoment\":null}", step.get("nextDose").toString());
        assertEquals("2026-12-19T06:00:00", step.get("lastDose").asText());

        JsonNode dose = json(call("GET /doses/current", null)).at("/doses/0");
        assertEquals("Losartán", dose.get("name").asText());
        assertEquals("2026-12-14T14:00:00", dose.get("dateTime").asText());
        assertTrue(dose.get("mealMoment").isNull());

        String mark = "{\"medicineId\":" + dose.get("medicineId") + ",\"dateTime\":" + dose.get("dateTime")
                + "}";
        APIGatewayV2HTTPResponse marked = call("POST /doses", mark);
        assertEquals(204, marked.getStatusCode());
        assertNull(marked.getBody());
        assertEquals(204, call("POST /doses", mark).getStatusCode(), "Repetir el botón no es un error");
        assertEquals(1, app.doses.all().size());

        JsonNode after = json(call("GET /doses/current", null));
        assertTrue(after.get("doses").isEmpty());
        assertTrue(after.at("/message/phrases/1").asText().contains("10 de la noche"), after.toString());
        assertEquals("2026-12-14T22:00:00",
                json(call("GET /medicines", null)).at("/steps/0/nextDose/dateTime").asText());
    }

    @Test
    void asksBeforeChangingADoseAndReceivesTheAnswer() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.read(OTHER_RX, every(8, "Losartán", "2 tab"));

        assertEquals("ASK_CHANGE", json(confirm(OTHER_RX, null)).get("outcome").asText());
        assertEquals("KEPT_CURRENT", json(confirm(OTHER_RX, "{\"answer\":\"NO\"}")).get("outcome").asText());
        assertEquals("CONFIRMED", json(confirm(OTHER_RX, "{\"answer\":\"YES\"}")).get("outcome").asText());
        assertEquals(400, confirm(OTHER_RX, "{\"answer\":\"SI\"}").getStatusCode());
        assertEquals(400, confirm(OTHER_RX, "{\"answer\":\"tal vez\"}").getStatusCode());
    }

    @Test
    void theFirstDoseIsALocalTimeNearNow() throws IOException {
        app.read(RX, every(8, "Losartán"));

        for (String wrong : List.of("2026-12-14T07:59:00", "2026-12-15T09:01:00", "2026-12-14T14:00:00Z", "ahora")) {
            APIGatewayV2HTTPResponse response = confirm(RX, "{\"firstDoseAt\":\"" + wrong + "\"}");
            assertEquals(400, response.getStatusCode(), wrong);
            assertEquals("INVALID_REQUEST", json(response).get("error").asText());
        }
        assertEquals("CONFIRMED",
                json(confirm(RX, "{\"firstDoseAt\":\"2026-12-14T09:00\"}")).get("outcome").asText());
    }

    @Test
    void aMedicineWithoutFixedHoursHasNoNextDose() throws IOException {
        app.readAndConfirm(RX, timesPerDay(5, "Aciclovir"));

        JsonNode step = json(call("GET /medicines", null)).at("/steps/0");
        assertTrue(step.get("nextDose").isNull());
        assertTrue(step.get("lastDose").isNull());
        assertEquals("5 veces al día", step.get("frequency").asText());
    }

    @Test
    void anIllegiblePhotoIsNotAnErrorAndTheSecondOneAsksForHelp() throws IOException {
        app.storage.uploadPhoto(USER, RX);
        app.reader.willRead(ReadingResult.illegible(IllegibleReason.BLURRY));

        assertEquals("RETAKE_PHOTO", json(read(RX, null)).get("outcome").asText());
        assertEquals("ASK_FOR_HELP", json(read(RX, "{\"attempt\":2}")).get("outcome").asText());
    }

    @Test
    void theSlowSpeedHasItsOwnAudio() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));

        String normal = json(medicines("normal")).at("/steps/0/message/audioUrl").asText();
        String slow = json(medicines("slow")).at("/steps/0/message/audioUrl").asText();

        assertFalse(normal.equals(slow));
        assertEquals(400, medicines("fast").getStatusCode());
    }

    @Test
    void theUserComesOnlyFromTheToken() {
        app.read(RX, every(8, "Losartán"));

        assertEquals(404, handler.handleRequest(event("POST /prescriptions/{id}/confirmation", null, "user-2")
                .withPathParameters(Map.of("id", RX)).build(), null).getStatusCode());
        assertEquals(400, confirm(RX, "{\"userId\":\"" + USER + "\"}").getStatusCode());
        assertEquals(401, handler.handleRequest(APIGatewayV2HTTPEvent.builder()
                .withRouteKey("GET /doses/current").build(), null).getStatusCode());
    }

    @Test
    void rejectsIncompleteRequests() {
        assertEquals(400, read("../otro", null).getStatusCode());
        assertEquals(400, read(RX, "{\"attempt\":0}").getStatusCode());
        assertEquals(400, read(RX, "{").getStatusCode());
        assertEquals(400, read(RX, "null").getStatusCode());
        assertEquals(400, confirm("../otro", null).getStatusCode());
        assertEquals(400, confirm(RX, "{\"replacedPrescriptionId\":\"../otro\"}").getStatusCode());
        assertEquals(400, call("POST /doses", "{\"medicineId\":\"" + RX + "\"}").getStatusCode());
        assertEquals(400, call("POST /doses", "{\"medicineId\":\"" + RX + "\",\"dateTime\":\"ayer\"}")
                .getStatusCode());
    }

    @Test
    void anUnknownFieldIsRejectedInsteadOfIgnored() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.read(OTHER_RX, every(8, "Metformina"));

        APIGatewayV2HTTPResponse response = confirm(OTHER_RX, "{\"reemplaza\":\"" + RX + "\"}");
        assertEquals(400, response.getStatusCode());
        assertEquals("INVALID_REQUEST", json(response).get("error").asText());
        assertEquals("El cuerpo trae un campo desconocido. Se aceptan: answer, firstDoseAt, replacedPrescriptionId",
                json(response).get("message").asText());
        assertEquals(1, json(call("GET /medicines", null)).get("steps").size(), "No se guardó la receta nueva");

        assertEquals(400, read(RX, "{\"intento\":2}").getStatusCode());
        assertEquals(400, call("POST /doses", "{\"medicineId\":\"" + RX
                + "\",\"dateTime\":\"2026-12-14T14:00:00\",\"fechaHora\":\"2026-12-14T14:00:00\"}").getStatusCode());
    }

    @Test
    void mapsWhatWentWrong() throws IOException {
        assertEquals("PRESCRIPTION_NOT_FOUND", json(read(RX, null)).get("error").asText());
        assertEquals("DOSE_NOT_FOUND", json(call("POST /doses", "{\"medicineId\":\"" + RX
                + "\",\"dateTime\":\"2026-12-14T14:00:00\"}")).get("error").asText());
        assertEquals("ROUTE_NOT_FOUND", json(call("GET /hola", null)).get("error").asText());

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
        assertTrue(bogota.get("doses").isEmpty());
        assertEquals(bogota, json(call("GET /doses/current", null)), "Sin encabezado es la hora de Colombia");

        JsonNode dose = json(callFrom("Europe/Madrid", "GET /doses/current", null)).at("/doses/0");
        assertEquals("2026-12-15T14:00:00", dose.get("dateTime").asText());

        String mark = "{\"medicineId\":" + dose.get("medicineId") + ",\"dateTime\":" + dose.get("dateTime")
                + "}";
        assertEquals(404, callFrom("America/Bogota", "POST /doses", mark).getStatusCode());
        assertEquals(204, callFrom("Europe/Madrid", "POST /doses", mark).getStatusCode());
        assertTrue(json(callFrom("Europe/Madrid", "GET /doses/current", null)).get("doses").isEmpty());
    }

    @Test
    void theDateIsAlsoTheOneWhereThePersonIs() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.clock.set(at(15, 16, 0)); // En Tokio ya son las 6:00 del día 16.

        assertEquals("2026-12-16T06:00:00", json(callFrom("Asia/Tokyo", "GET /doses/current", null))
                .at("/doses/0/dateTime").asText());
    }

    @Test
    void theTimeZoneHeaderIgnoresCaseAndRejectsUnknownZones() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.clock.set(at(15, 8, 0));

        for (String name : List.of("X-Time-Zone", "x-time-zone"))
            assertEquals(1, json(handler.handleRequest(event("GET /doses/current", null, USER)
                    .withHeaders(Map.of(name, "Europe/Madrid")).build(), null)).get("doses").size());
        assertEquals(200, callFrom(" ", "GET /doses/current", null).getStatusCode());

        for (String unknown : List.of("Europe/Macondo", "hora de aquí")) {
            APIGatewayV2HTTPResponse response = callFrom(unknown, "GET /doses/current", null);
            assertEquals(400, response.getStatusCode());
            assertEquals("INVALID_REQUEST", json(response).get("error").asText());
        }
    }

    @Test
    void theTreatmentListCarriesTheNameAndDoseOfEachMedicine() throws IOException {
        app.readAndConfirm(RX, every(8, "Losartán", "1 tableta"));

        JsonNode step = json(call("GET /medicines", null)).at("/steps/0");
        assertEquals("Losartán", step.get("name").asText());
        assertEquals("1 tableta", step.get("dose").asText());
        assertEquals("PILL", step.get("form").asText(), "Lo que ya devolvía sigue igual");
    }

    @Test
    void aLegibleReadingBringsTheMedicinesAndAnIllegibleOneBringsNone() throws IOException {
        app.storage.uploadPhoto(USER, RX);
        app.reader.willRead(new ReadingResult(List.of(every(8, "Losartán"), every(12, "Metformina", "2 tab")),
                null));

        JsonNode reading = json(read(RX, null));
        assertEquals("LEGIBLE", reading.get("outcome").asText());
        assertEquals(2, reading.get("medicines").size());
        assertEquals("Losartán", reading.at("/medicines/0/name").asText());
        assertEquals("1 tab", reading.at("/medicines/0/dose").asText());
        assertEquals("PILL", reading.at("/medicines/0/form").asText());

        app.storage.uploadPhoto(USER, OTHER_RX);
        app.reader.willRead(ReadingResult.illegible(IllegibleReason.DARK));
        JsonNode illegible = json(read(OTHER_RX, null));
        assertEquals("RETAKE_PHOTO", illegible.get("outcome").asText());
        assertEquals(0, illegible.get("medicines").size(), "Una foto ilegible no trae datos de la receta");
    }

    @Test
    void theHistoryOfDosesDefaultsToSevenDaysAndAcceptsAnotherRange() throws IOException {
        app.clock.set(at(14, 9, 0));
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.clock.set(at(14, 14, 5));
        app.registerDose.execute(USER, app.savedMedicine(RX).id(), at(14, 14, 0));
        app.clock.set(at(15, 9, 0));

        JsonNode week = json(history(null));
        assertEquals("2026-12-09", week.get("from").asText());
        assertEquals("2026-12-15", week.get("to").asText());
        assertEquals(3, week.get("doses").size());
        assertEquals("TAKEN", week.at("/doses/2/status").asText());
        assertEquals("2026-12-14T14:05:00", week.at("/doses/2/administeredAt").asText());
        assertEquals("Losartán", week.at("/doses/2/medicineName").asText());
        assertEquals("WITHOUT_REGISTRATION", week.at("/doses/0/status").asText());
        assertTrue(week.at("/doses/0/administeredAt").isNull());

        JsonNode today = json(history("1"));
        assertEquals("2026-12-15", today.get("from").asText());
        assertEquals(1, today.get("doses").size());

        for (String wrong : List.of("0", "31", "hola", "-1")) {
            APIGatewayV2HTTPResponse response = history(wrong);
            assertEquals(400, response.getStatusCode(), "days=" + wrong);
            assertEquals("INVALID_REQUEST", json(response).get("error").asText());
        }
    }

    @Test
    void theHistoryComesOnlyFromTheToken() throws IOException {
        app.clock.set(at(14, 9, 0));
        app.readAndConfirm(RX, every(8, "Losartán"));
        app.clock.set(at(15, 9, 0));

        assertEquals(0, json(handler.handleRequest(event("GET /doses", null, "user-2").build(), null))
                .get("doses").size());
        assertEquals(401, handler.handleRequest(APIGatewayV2HTTPEvent.builder()
                .withRouteKey("GET /doses").build(), null).getStatusCode());
    }

    @Test
    void healthDataIsNotCached() {
        assertEquals("no-store", call("GET /doses/current", null).getHeaders().get("Cache-Control"));
    }

    private APIGatewayV2HTTPResponse failingWith(RuntimeException error) {
        return new Handler(zone -> new UseCases(null, null, null, null, userId -> {
            throw error;
        }, null, null)).handleRequest(event("GET /doses/current", null, USER).build(), null);
    }

    private APIGatewayV2HTTPResponse call(String route, String body) {
        return handler.handleRequest(event(route, body, USER).build(), null);
    }

    private APIGatewayV2HTTPResponse history(String days) {
        APIGatewayV2HTTPEvent.APIGatewayV2HTTPEventBuilder request = event("GET /doses", null, USER);
        return handler.handleRequest(days == null ? request.build()
                : request.withQueryStringParameters(Map.of("days", days)).build(), null);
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
