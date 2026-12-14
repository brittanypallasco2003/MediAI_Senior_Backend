package com.mediai.senior.infrastructure.adapters.output.dynamodb;

import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.EXPIRES_AT;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.PK;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.RETENTION_DAYS;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.SK;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.STATUS;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.data;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.epochSeconds;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.putData;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.text;
import static com.mediai.senior.infrastructure.adapters.output.dynamodb.DynamoTable.userKey;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.repository.PrescriptionRepository;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/** PK = USER#{usuario}, SK = RX#{receta}. */
public final class DynamoPrescriptionRepository implements PrescriptionRepository {

    private static final String KEY_PREFIX = "RX#";

    private final DynamoDbClient dynamo;
    private final String table;
    private final Clock clock;

    public DynamoPrescriptionRepository(DynamoDbClient dynamo, String table, Clock clock) {
        this.dynamo = dynamo;
        this.table = table;
        this.clock = clock;
    }

    @Override
    public Optional<Prescription> findById(String userId, String prescriptionId) {
        Map<String, AttributeValue> item = dynamo.getItem(get -> get
                .tableName(table)
                .consistentRead(true)
                .key(Map.of(PK, text(userKey(userId)), SK, text(KEY_PREFIX + prescriptionId))))
                .item();
        return item.isEmpty() ? Optional.empty() : Optional.of(data(item, Prescription.class));
    }

    /** La lectura es consistente: lo que se acaba de confirmar debe aparecer de inmediato. */
    @Override
    public List<Prescription> findActive(String userId) {
        return dynamo.queryPaginator(query -> query
                .tableName(table)
                .consistentRead(true)
                .keyConditionExpression(PK + " = :user AND begins_with(" + SK + ", :prefix)")
                .filterExpression(STATUS + " = :active")
                .expressionAttributeValues(Map.of(
                        ":user", text(userKey(userId)),
                        ":prefix", text(KEY_PREFIX),
                        ":active", text(StatusEnum.ACTIVE.name()))))
                .items().stream()
                .map(item -> data(item, Prescription.class))
                .sorted(Comparator.comparing(Prescription::startDate))
                .toList();
    }

    /** La condición la evalúa DynamoDB al escribir, así que sirve aunque lleguen dos a la vez. */
    @Override
    public Prescription saveReading(Prescription reading) {
        try {
            dynamo.putItem(put -> put
                    .tableName(table)
                    .item(item(reading))
                    .conditionExpression("attribute_not_exists(" + PK + ") OR (" + STATUS + " = :pending AND "
                            + EXPIRES_AT + " < :now)")
                    .expressionAttributeValues(Map.of(
                            ":pending", text(StatusEnum.PENDING.name()),
                            ":now", epochSeconds(reading.createdAt(), clock.getZone())))
                    .returnValuesOnConditionCheckFailure(ReturnValuesOnConditionCheckFailure.ALL_OLD));
            return reading;
        } catch (ConditionalCheckFailedException e) {
            return data(e.item(), Prescription.class);
        }
    }

    @Override
    public void saveAll(List<Prescription> prescriptions) {
        if (prescriptions.size() == 1) {
            // Una transacción falla si coincide con otra: aquí bastaría con tocar "Sí" dos veces.
            dynamo.putItem(put -> put.tableName(table).item(item(prescriptions.getFirst())));
            return;
        }
        dynamo.transactWriteItems(write -> write.transactItems(prescriptions.stream()
                .map(prescription -> TransactWriteItem.builder()
                        .put(put -> put.tableName(table).item(item(prescription)))
                        .build())
                .toList()));
    }

    private Map<String, AttributeValue> item(Prescription prescription) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put(PK, text(userKey(prescription.userId())));
        item.put(SK, text(KEY_PREFIX + prescription.id()));
        item.put(STATUS, text(prescription.status().name()));
        expiration(prescription).ifPresent(
                moment -> item.put(EXPIRES_AT, epochSeconds(moment, clock.getZone())));
        putData(item, prescription);
        return item;
    }

    /** Vacío en una receta activa sin fecha final: no se borra sola. */
    private Optional<LocalDateTime> expiration(Prescription prescription) {
        return switch (prescription.status()) {
            case PENDING -> Optional.of(prescription.createdAt().plus(Prescription.READING_VALIDITY));
            case ACTIVE -> Optional.ofNullable(prescription.endDate())
                    .map(lastDay -> lastDay.plusDays(RETENTION_DAYS).atStartOfDay());
            case INACTIVE -> Optional.of(LocalDateTime.now(clock).plusDays(RETENTION_DAYS));
        };
    }
}
