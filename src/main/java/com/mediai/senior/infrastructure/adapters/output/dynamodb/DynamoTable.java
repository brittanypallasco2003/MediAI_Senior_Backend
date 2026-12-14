package com.mediai.senior.infrastructure.adapters.output.dynamodb;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * Nombres y formatos de la tabla única. Los datos van como JSON en un atributo; aparte solo está lo
 * que DynamoDB necesita para buscar, filtrar o borrar.
 */
final class DynamoTable {

    static final String PK = "PK";
    static final String SK = "SK";
    static final String STATUS = "estado";
    /** Segundos desde 1970: DynamoDB borra el registro después de este momento, no al instante. */
    static final String EXPIRES_AT = "vence";

    /** Lo que ya no se usa se borra a los 30 días, porque son datos de salud. */
    static final int RETENTION_DAYS = 30;

    private static final String DATA = "datos";

    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private DynamoTable() {
    }

    static String userKey(String userId) {
        return "USER#" + userId;
    }

    static AttributeValue text(String value) {
        return AttributeValue.fromS(value);
    }

    static AttributeValue epochSeconds(LocalDateTime moment, ZoneId zone) {
        return AttributeValue.fromN(Long.toString(moment.atZone(zone).toEpochSecond()));
    }

    static void putData(Map<String, AttributeValue> item, Object value) {
        try {
            item.put(DATA, text(JSON.writeValueAsString(value)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir a JSON " + value.getClass().getSimpleName());
        }
    }

    static <T> T data(Map<String, AttributeValue> item, Class<T> type) {
        try {
            return JSON.readValue(item.get(DATA).s(), type);
        } catch (JsonProcessingException e) {
            // Sin la causa: su mensaje puede incluir datos de salud y terminaría en el registro.
            throw new IllegalStateException("No se pudo leer un registro de " + type.getSimpleName());
        }
    }
}
