package com.mediai.senior.infrastructure.adapters.output.dynamodb;

import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.EXPIRES_AT;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.PK;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.RETENTION_DAYS;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.SK;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.data;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.epochSeconds;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.putData;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.text;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.userKey;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mediai.senior.domain.repository.DoseRepository;
import com.mediai.senior.domain.valueobjects.DoseAdministration;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/** PK = USER#{usuario}, SK = TOMA#{fecha}#{medicina}#{hora}. */
public final class DynamoDoseRepository implements DoseRepository {

    private static final String KEY_PREFIX = "TOMA#";
    /** Va después de cualquier carácter de un id, así el rango incluye todo el último día. */
    private static final String AFTER_ANY_ID = "~";

    private final DynamoDbClient dynamo;
    private final String table;
    private final ZoneId zone;

    public DynamoDoseRepository(DynamoDbClient dynamo, String table, ZoneId zone) {
        this.dynamo = dynamo;
        this.table = table;
        this.zone = zone;
    }

    /** Si el botón se toca dos veces, queda la primera marca con su hora real. */
    @Override
    public void save(String userId, DoseAdministration dose) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put(PK, text(userKey(userId)));
        item.put(SK, text(KEY_PREFIX + dose.date() + "#" + dose.medicineId() + "#" + dose.scheduledHour()));
        item.put(EXPIRES_AT, epochSeconds(dose.date().plusDays(RETENTION_DAYS).atStartOfDay(), zone));
        putData(item, dose);
        try {
            dynamo.putItem(put -> put.tableName(table).item(item)
                    .conditionExpression("attribute_not_exists(" + PK + ")"));
        } catch (ConditionalCheckFailedException e) {
            // Ya estaba marcada.
        }
    }

    /** La clave solo ordena por día; la hora exacta se filtra aquí. Son pocas tomas por día. */
    @Override
    public List<DoseAdministration> findBetween(String userId, LocalDateTime from, LocalDateTime to) {
        return dynamo.queryPaginator(query -> query
                .tableName(table)
                .consistentRead(true)
                .keyConditionExpression(PK + " = :user AND " + SK + " BETWEEN :from AND :to")
                .expressionAttributeValues(Map.of(
                        ":user", text(userKey(userId)),
                        ":from", text(KEY_PREFIX + from.toLocalDate() + "#"),
                        ":to", text(KEY_PREFIX + to.toLocalDate() + "#" + AFTER_ANY_ID))))
                .items().stream()
                .map(item -> data(item, DoseAdministration.class))
                .filter(dose -> !scheduledAt(dose).isBefore(from) && !scheduledAt(dose).isAfter(to))
                .toList();
    }

    private static LocalDateTime scheduledAt(DoseAdministration dose) {
        return dose.date().atTime(dose.scheduledHour());
    }
}
