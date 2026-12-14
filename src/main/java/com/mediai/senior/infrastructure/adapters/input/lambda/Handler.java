package com.mediai.senior.infrastructure.adapters.input.lambda;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.mediai.senior.application.ports.input.ConfirmPrescriptionUseCase.ChangeAnswer;
import com.mediai.senior.application.ports.input.FindDosesUseCase;
import com.mediai.senior.domain.enums.SpeechSpeed;
import com.mediai.senior.domain.exceptions.DoseNotFoundException;
import com.mediai.senior.domain.exceptions.InvalidFirstDoseException;
import com.mediai.senior.domain.exceptions.InvalidPhotoException;
import com.mediai.senior.domain.exceptions.InvalidPrescriptionStateException;
import com.mediai.senior.domain.exceptions.PrescriptionNotFoundException;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.request.ConfirmPrescriptionRequest;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.request.ReadPrescriptionRequest;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.request.RegisterDoseRequest;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.response.CurrentDoseResponse;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.response.DoseHistoryResponse;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.response.ErrorResponse;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.response.PhotoUploadResponse;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.response.PrescriptionConfirmationResponse;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.response.PrescriptionReadingResponse;
import com.mediai.senior.infrastructure.adapters.input.lambda.dto.response.TreatmentResponse;
import com.mediai.senior.infrastructure.config.Dependencies;
import com.mediai.senior.infrastructure.config.UseCases;

/** Traduce HTTP a casos de uso. El contrato está en README.md. */
public class Handler implements RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse> {

    private static final Logger LOG = System.getLogger(Handler.class.getName());

    /** Rechaza los campos que no conoce: ignorar uno mal escrito sumaría una receta en vez de reemplazarla. */
    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    /** Zona de la persona, como "Europe/Madrid": decide qué hora es para ella. */
    private static final String TIME_ZONE = "X-Time-Zone";

    /** Una semana alcanza para el historial que muestra la aplicación. */
    private static final int DEFAULT_HISTORY_DAYS = 7;

    private final Function<ZoneId, UseCases> useCasesIn;

    /** La usa Lambda. */
    public Handler() {
        this(new Dependencies().useCases());
    }

    /** @param useCasesIn los casos de uso con la hora de la zona que recibe */
    public Handler(Function<ZoneId, UseCases> useCasesIn) {
        this.useCasesIn = useCasesIn;
    }

    @Override
    public APIGatewayV2HTTPResponse handleRequest(APIGatewayV2HTTPEvent event, Context context) {
        try {
            return route(event, userId(event));
        } catch (InvalidRequestException e) {
            return error(400, "INVALID_REQUEST", e.getMessage());
        } catch (InvalidFirstDoseException e) {
            return error(400, "INVALID_REQUEST",
                    "firstDoseAt debe estar entre una hora antes y 24 horas después de ahora");
        } catch (PrescriptionNotFoundException e) {
            return error(404, "PRESCRIPTION_NOT_FOUND", "No encontramos esa receta.");
        } catch (DoseNotFoundException e) {
            return error(404, "DOSE_NOT_FOUND", "Esa toma no se puede marcar ahora.");
        } catch (InvalidPrescriptionStateException e) {
            return error(409, "PRESCRIPTION_NOT_CONFIRMABLE", "Esa receta ya no se puede confirmar.");
        } catch (InvalidPhotoException e) {
            return error(422, "INVALID_PHOTO", "No pudimos abrir la foto. Tome otra, por favor.");
        } catch (RuntimeException e) {
            // Solo la ruta y el error: el evento trae el token y los datos del usuario.
            LOG.log(Level.ERROR, "Falló " + event.getRouteKey(), e);
            return error(500, "INTERNAL_ERROR", "Algo falló. Intente otra vez en un momento.");
        }
    }

    private APIGatewayV2HTTPResponse route(APIGatewayV2HTTPEvent event, String userId) {
        if (userId == null)
            return error(401, "UNAUTHORIZED", "Inicie sesión otra vez.");
        UseCases useCases = useCasesIn.apply(zone(event));
        return switch (event.getRouteKey()) {
            case "GET /prescriptions/upload-url" -> json(200, PhotoUploadResponse.of(
                    useCases.requestPhotoUpload().execute(userId)));
            case "POST /prescriptions/{id}/reading" -> read(useCases, event, userId);
            case "POST /prescriptions/{id}/confirmation" -> confirm(useCases, event, userId);
            case "GET /medicines" -> json(200, TreatmentResponse.of(
                    useCases.findPrescription().execute(userId, speed(event))));
            case "GET /doses/current" -> json(200, CurrentDoseResponse.of(useCases.currentDose().execute(userId)));
            case "POST /doses" -> registerDose(useCases, event, userId);
            case "GET /doses" -> json(200, DoseHistoryResponse.of(
                    useCases.findDoses().execute(userId, days(event))));
            case null, default -> error(404, "ROUTE_NOT_FOUND", "Ruta no encontrada.");
        };
    }

    private APIGatewayV2HTTPResponse read(UseCases useCases, APIGatewayV2HTTPEvent event, String userId) {
        String prescriptionId = prescriptionId(event);
        Integer attempt = body(event, ReadPrescriptionRequest.class).attempt();
        if (attempt != null && attempt < 1)
            throw new InvalidRequestException("attempt debe ser 1 o más");
        return json(200, PrescriptionReadingResponse.of(
                useCases.readPrescription().execute(userId, prescriptionId, attempt == null ? 1 : attempt)));
    }

    private APIGatewayV2HTTPResponse confirm(UseCases useCases, APIGatewayV2HTTPEvent event, String userId) {
        String prescriptionId = prescriptionId(event);
        ConfirmPrescriptionRequest request = body(event, ConfirmPrescriptionRequest.class);
        String replaced = request.replacedPrescriptionId() == null ? null
                : requireId(request.replacedPrescriptionId(), "replacedPrescriptionId");
        return json(200, PrescriptionConfirmationResponse.of(useCases.confirmPrescription().execute(
                userId, prescriptionId, replaced, answer(request.answer()), request.firstDoseAt())));
    }

    private APIGatewayV2HTTPResponse registerDose(UseCases useCases, APIGatewayV2HTTPEvent event, String userId) {
        RegisterDoseRequest request = body(event, RegisterDoseRequest.class);
        if (request.dateTime() == null)
            throw new InvalidRequestException("Falta dateTime");
        useCases.registerDose().execute(userId, requireId(request.medicineId(), "medicineId"),
                request.dateTime());
        return response(204, null);
    }

    /** API Gateway ya validó el token; el "sub" identifica al usuario y no se puede falsificar. */
    private static String userId(APIGatewayV2HTTPEvent event) {
        var context = event.getRequestContext();
        if (context == null || context.getAuthorizer() == null || context.getAuthorizer().getJwt() == null)
            return null;
        Map<String, String> claims = context.getAuthorizer().getJwt().getClaims();
        return claims == null ? null : claims.get("sub");
    }

    private static String prescriptionId(APIGatewayV2HTTPEvent event) {
        Map<String, String> path = event.getPathParameters();
        return requireId(path == null ? null : path.get("id"), "id");
    }

    /** Una zona desconocida es un error: suponer otra daría mal la hora de una medicina. */
    private static ZoneId zone(APIGatewayV2HTTPEvent event) {
        String name = header(event, TIME_ZONE);
        if (name == null || name.isBlank())
            return Dependencies.BOGOTA;
        try {
            return ZoneId.of(name.strip());
        } catch (DateTimeException e) {
            throw new InvalidRequestException(TIME_ZONE + " no es una zona horaria válida");
        }
    }

    /** API Gateway entrega los nombres en minúsculas; HTTP no distingue entre unas y otras. */
    private static String header(APIGatewayV2HTTPEvent event, String name) {
        Map<String, String> headers = event.getHeaders();
        return headers == null ? null : headers.entrySet().stream()
                .filter(header -> header.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }

    private static SpeechSpeed speed(APIGatewayV2HTTPEvent event) {
        Map<String, String> query = event.getQueryStringParameters();
        return switch (query == null ? null : query.get("speed")) {
            case null -> SpeechSpeed.NORMAL;
            case "normal" -> SpeechSpeed.NORMAL;
            case "slow" -> SpeechSpeed.SLOW;
            default -> throw new InvalidRequestException("speed debe ser normal o slow");
        };
    }

    /** `days` es opcional: sin él se devuelve la última semana. */
    private static int days(APIGatewayV2HTTPEvent event) {
        Map<String, String> query = event.getQueryStringParameters();
        String value = query == null ? null : query.get("days");
        if (value == null || value.isBlank())
            return DEFAULT_HISTORY_DAYS;
        try {
            int days = Integer.parseInt(value.strip());
            if (days >= 1 && days <= FindDosesUseCase.MAX_DAYS)
                return days;
        } catch (NumberFormatException e) {
            // Cae en el mismo error que un número fuera del rango.
        }
        throw new InvalidRequestException("days debe estar entre 1 y " + FindDosesUseCase.MAX_DAYS);
    }

    private static ChangeAnswer answer(String answer) {
        return switch (answer) {
            case null -> ChangeAnswer.NOT_ASKED;
            case "YES" -> ChangeAnswer.YES;
            case "NO" -> ChangeAnswer.NO;
            default -> throw new InvalidRequestException("answer debe ser YES o NO");
        };
    }

    /** Los id forman parte de claves de S3 y DynamoDB: solo se acepta el formato que crea la app. */
    private static String requireId(String value, String field) {
        try {
            if (value != null && UUID.fromString(value).toString().equals(value))
                return value;
        } catch (IllegalArgumentException e) {
            // Responde igual que si faltara.
        }
        throw new InvalidRequestException("Falta " + field + " o no es válido");
    }

    /** Sin cuerpo equivale a un objeto vacío: cada ruta revisa los campos que le faltan. */
    private static <T> T body(APIGatewayV2HTTPEvent event, Class<T> type) {
        String body = event.getBody() == null || event.getBody().isBlank() ? "{}" : event.getBody();
        try {
            T value = event.getIsBase64Encoded()
                    ? JSON.readValue(new String(Base64.getDecoder().decode(body), StandardCharsets.UTF_8), type)
                    : JSON.readValue(body, type);
            if (value != null)
                return value;
        } catch (UnrecognizedPropertyException e) {
            throw new InvalidRequestException("El cuerpo trae un campo desconocido. Se aceptan: "
                    + e.getKnownPropertyIds().stream().map(String::valueOf).sorted()
                            .collect(Collectors.joining(", ")));
        } catch (JsonProcessingException | IllegalArgumentException e) {
            // El detalle repetiría lo que se envió.
        }
        throw new InvalidRequestException("El cuerpo no es un JSON válido");
    }

    private static APIGatewayV2HTTPResponse error(int status, String code, String message) {
        return json(status, new ErrorResponse(code, message));
    }

    private static APIGatewayV2HTTPResponse json(int status, Object body) {
        try {
            return response(status, JSON.writeValueAsString(body));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo escribir la respuesta");
        }
    }

    private static APIGatewayV2HTTPResponse response(int status, String body) {
        return APIGatewayV2HTTPResponse.builder()
                .withStatusCode(status)
                // Son datos de salud: ni el navegador ni un proxy deben guardarlos.
                .withHeaders(Map.of("Content-Type", "application/json; charset=utf-8", "Cache-Control", "no-store"))
                .withBody(body)
                .build();
    }
}
