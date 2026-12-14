package com.mediai.senior.infrastructure.adapters.output.dynamodb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import software.amazon.dynamodb.services.local.embedded.DynamoDBEmbedded;
import software.amazon.dynamodb.services.local.shared.access.AmazonDynamoDBLocal;
import com.mediai.senior.application.SettableClock;
import com.mediai.senior.domain.Fixtures;
import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.valueobjects.DoseAdministration;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

/** Usa el DynamoDB local de AWS, para que las condiciones y las claves se evalúen de verdad. */
class DynamoRepositoriesTest {

    private static final String TABLE = "prueba";
    private static final String USER = "user-1";
    private static final LocalDateTime NOW = Fixtures.MONDAY;
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    private static AmazonDynamoDBLocal local;
    private static DynamoDbClient dynamo;

    private final SettableClock clock = new SettableClock(NOW);
    private final DynamoPrescriptionRepository prescriptions = new DynamoPrescriptionRepository(dynamo, TABLE, clock);
    private final DynamoDoseRepository doses = new DynamoDoseRepository(dynamo, TABLE, BOGOTA);

    @BeforeAll
    static void start() {
        local = DynamoDBEmbedded.create();
        dynamo = local.dynamoDbClient();
    }

    @AfterAll
    static void stop() {
        local.shutdownNow();
    }

    @BeforeEach
    void emptyTable() {
        if (dynamo.listTables().tableNames().contains(TABLE))
            dynamo.deleteTable(delete -> delete.tableName(TABLE));
        dynamo.createTable(create -> create.tableName(TABLE)
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(
                        pk -> pk.attributeName("PK").attributeType(ScalarAttributeType.S),
                        sk -> sk.attributeName("SK").attributeType(ScalarAttributeType.S))
                .keySchema(
                        pk -> pk.attributeName("PK").keyType(KeyType.HASH),
                        sk -> sk.attributeName("SK").keyType(KeyType.RANGE)));
    }

    @Test
    void nothingIsLostWhenSaving() {
        Prescription full = Fixtures.active(Fixtures.every(8, 5), Fixtures.timesPerDay(5),
                Fixtures.withMeals(2, MealMoment.BREAKFAST, MealMoment.DINNER),
                Fixtures.detailed("5 ml", "oftálmica", null, "ojo derecho & izquierdo", true),
                Fixtures.startingAt(NOW.plusMinutes(20), Fixtures.every(10, 5)));
        prescriptions.saveAll(List.of(full));

        assertEquals(Optional.of(full), prescriptions.findById(USER, full.id()));
        assertEquals(List.of(full), prescriptions.findActive(USER));
    }

    /** Así quedó guardada una receta antes de que existiera firstDose. */
    @Test
    void aPrescriptionSavedWithoutFirstDoseKeepsItsHours() {
        Prescription old = Fixtures.active(Fixtures.every(8, 5));
        prescriptions.saveAll(List.of(old));
        Map<String, AttributeValue> item = new HashMap<>(item("RX#rx-1"));
        String withoutFirstDose = item.get("datos").s().replace("\"firstDose\":null,", "");
        assertFalse(withoutFirstDose.contains("firstDose"));
        item.put("datos", AttributeValue.fromS(withoutFirstDose));
        dynamo.putItem(put -> put.tableName(TABLE).item(item));

        Medicine medicine = prescriptions.findActive(USER).getFirst().medicines().getFirst();
        assertEquals(old.medicines().getFirst(), medicine);
        assertEquals(List.of(LocalTime.of(6, 0), LocalTime.of(14, 0), LocalTime.of(22, 0)), medicine.hours());
        assertFalse(medicine.needsFirstDose());
    }

    @Test
    void aPrescriptionFromAnotherUserIsNotFound() {
        prescriptions.saveAll(List.of(Fixtures.active(Fixtures.every(8, 5))));

        assertTrue(prescriptions.findById("user-2", "rx-1").isEmpty());
        assertTrue(prescriptions.findActive("user-2").isEmpty());
    }

    @Test
    void theFirstReadingWins() {
        Prescription first = Fixtures.pending(Fixtures.every(8, 5));
        Prescription second = Fixtures.pending(Fixtures.every(6, 5));

        assertEquals(first, prescriptions.saveReading(first));
        assertEquals(first, prescriptions.saveReading(second));
        assertEquals(Optional.of(first), prescriptions.findById(USER, "rx-1"));
    }

    @Test
    void aLateReadingDoesNotOverwriteAConfirmedPrescription() {
        Prescription confirmed = Fixtures.active(Fixtures.every(8, 5));
        prescriptions.saveAll(List.of(confirmed));

        assertEquals(confirmed, prescriptions.saveReading(Fixtures.pending(Fixtures.every(6, 5))));
        assertEquals(Optional.of(confirmed), prescriptions.findById(USER, "rx-1"));
    }

    @Test
    void anExpiredReadingThatDynamoHasNotDeletedIsReplaced() {
        prescriptions.saveReading(Fixtures.pending(Fixtures.every(8, 5)));
        Prescription nextDay = reading(NOW.plusHours(25), Fixtures.every(6, 5));

        assertEquals(nextDay, prescriptions.saveReading(nextDay));
        assertEquals(Optional.of(nextDay), prescriptions.findById(USER, "rx-1"));
    }

    @Test
    void onlyActivePrescriptionsFromOldestToNewest() {
        Prescription newer = withId("rx-a", Fixtures.activeSince(NOW.plusDays(1), Fixtures.every(8, 5)));
        Prescription older = withId("rx-b", Fixtures.active(Fixtures.every(8, 5)));
        prescriptions.saveAll(List.of(newer, older,
                withId("rx-c", Fixtures.active(Fixtures.every(8, 5)).deactivate()),
                withId("rx-d", Fixtures.pending(Fixtures.every(8, 5)))));

        assertEquals(List.of(older, newer), prescriptions.findActive(USER));
    }

    @Test
    void savesAllOrNothing() {
        Prescription valid = Fixtures.active(Fixtures.every(8, 5));
        // DynamoDB rechaza dos escrituras del mismo registro en una transacción.
        List<Prescription> rejected = List.of(valid, withId("rx-2", valid), withId("rx-2", valid));

        assertThrows(RuntimeException.class, () -> prescriptions.saveAll(rejected));
        assertTrue(prescriptions.findActive(USER).isEmpty());
    }

    @Test
    void expiresReadingsAfterADayAndFinishedTreatmentsAfterAMonth() {
        prescriptions.saveReading(Fixtures.pending(Fixtures.every(8, 5)));
        assertEquals(epoch(NOW.plusHours(24)), expiration("RX#rx-1"));

        Prescription active = Fixtures.active(Fixtures.every(8, 5));
        prescriptions.saveAll(List.of(active));
        assertEquals(epoch(active.endDate().plusDays(30).atStartOfDay()), expiration("RX#rx-1"));

        prescriptions.saveAll(List.of(active.deactivate()));
        assertEquals(epoch(NOW.plusDays(30)), expiration("RX#rx-1"));

        prescriptions.saveAll(List.of(Fixtures.active(Fixtures.every(8, null))));
        assertFalse(item("RX#rx-1").containsKey("vence"));
    }

    @Test
    void markingADoseTwiceKeepsTheFirst() {
        DoseAdministration first = dose("med-1", at(14, 14), at(14, 14));
        doses.save(USER, first);
        doses.save(USER, dose("med-1", at(14, 14), at(14, 15)));

        assertEquals(List.of(first), doses.findBetween(USER, at(14, 0), at(14, 23)));
    }

    @Test
    void findsDosesBetweenTwoMomentsIncludingBoth() {
        IntStream.of(5, 6, 22, 23).forEach(hour -> doses.save(USER, dose("med-1", at(14, hour), at(14, hour))));
        doses.save(USER, dose("med-2", at(15, 1), at(15, 1)));
        doses.save(USER, dose("med-2", at(15, 2), at(15, 2)));
        doses.save("user-2", dose("med-3", at(14, 23), at(14, 23)));

        assertEquals(List.of(at(14, 6), at(14, 22), at(14, 23), at(15, 1)),
                doses.findBetween(USER, at(14, 6), at(15, 1)).stream()
                        .map(dose -> dose.date().atTime(dose.scheduledHour())).sorted().toList());
        assertEquals(1, doses.findBetween(USER, at(14, 22), at(14, 22)).size());
    }

    private static Prescription reading(LocalDateTime createdAt, Medicine medicine) {
        return new Prescription("rx-1", USER, StatusEnum.PENDING, createdAt, null, LocalTime.of(6, 0), null,
                List.of(medicine));
    }

    private static Prescription withId(String id, Prescription from) {
        return new Prescription(id, from.userId(), from.status(), from.createdAt(), from.startDate(),
                from.startHour(), from.endDate(), from.medicines());
    }

    private static DoseAdministration dose(String medicineId, LocalDateTime scheduled, LocalDateTime administered) {
        return new DoseAdministration(medicineId, "Losartán", "1 tab", scheduled.toLocalDate(),
                scheduled.toLocalTime(), administered);
    }

    private static LocalDateTime at(int day, int hour) {
        return LocalDateTime.of(2026, 12, day, hour, 0);
    }

    private static String epoch(LocalDateTime moment) {
        return Long.toString(moment.atZone(BOGOTA).toEpochSecond());
    }

    private static String expiration(String sortKey) {
        return item(sortKey).get("vence").n();
    }

    private static Map<String, AttributeValue> item(String sortKey) {
        return dynamo.getItem(get -> get.tableName(TABLE).key(Map.of(
                "PK", AttributeValue.fromS("USER#" + USER), "SK", AttributeValue.fromS(sortKey)))).item();
    }
}
