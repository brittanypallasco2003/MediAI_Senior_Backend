package com.mediai.senior.domain.valueobjects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.domain.enums.Confidence;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.valueobjects.ReadingResult.Field;
import com.mediai.senior.domain.valueobjects.ReadingResult.Frequency;
import com.mediai.senior.domain.valueobjects.ReadingResult.IllegibleReason;
import com.mediai.senior.domain.valueobjects.ReadingResult.MedicineReading;

class ReadingResultTest {

    private static final Field<String> NAME = high("Losartán");
    private static final Field<String> DOSE = high("1 tab");
    private static final Field<Frequency> FREQUENCY = high(new Frequency("cada 8 horas", 8, null, List.of(), false));

    @Test
    void reliableReadingIsLegible() {
        assertTrue(result(reading(NAME, DOSE, FREQUENCY, high("con comida"))).isLegible());
    }

    @Test
    void lowConfidenceInAnEssentialFieldDiscardsTheWholeReading() {
        MedicineReading good = reading(NAME, DOSE, FREQUENCY, Field.absent());

        for (MedicineReading doubtful : List.of(
                reading(low("Losartán"), DOSE, FREQUENCY, Field.absent()),
                reading(NAME, low("1 tab"), FREQUENCY, Field.absent()),
                reading(NAME, DOSE, low(FREQUENCY.value()), Field.absent()))) {
            ReadingResult result = result(good, doubtful);

            assertFalse(result.isLegible());
            assertEquals(IllegibleReason.UNCLEAR, result.reason());
            assertEquals(List.of(), result.medicines());
        }
    }

    @Test
    void missingNameOrNoMedicinesIsIllegible() {
        assertFalse(result(reading(Field.absent(), DOSE, FREQUENCY, Field.absent())).isLegible());
        assertFalse(result().isLegible());
    }

    @Test
    void incompleteDataCountsAsLowConfidence() {
        assertFalse(result(reading(NAME, null, FREQUENCY, Field.absent())).isLegible());
        assertFalse(result(reading(NAME, new Field<>("1 tab", null), FREQUENCY, Field.absent())).isLegible());
    }

    @Test
    void absentFieldsStayEmpty() {
        ReadingResult result = result(reading(NAME, Field.absent(), Field.absent(), Field.absent()));
        Medicine medicine = result.medicines().getFirst().toMedicine("med-1");

        assertTrue(result.isLegible());
        assertNull(medicine.dose());
        assertNull(medicine.originalText());
        assertFalse(medicine.hasUnreadableDetails());
    }

    @Test
    void absentFieldNeverKeepsAGuessedValue() {
        assertNull(new Field<>("500 mg", Confidence.ABSENT).value());
        assertEquals(Confidence.ABSENT, new Field<>(" ", Confidence.HIGH).confidence());
    }

    @Test
    void lowConfidenceInASecondaryFieldIsDroppedAndFlagged() {
        ReadingResult result = result(reading(NAME, DOSE, FREQUENCY, low("con comida")));
        Medicine medicine = result.medicines().getFirst().toMedicine("med-1");

        assertNull(medicine.instructions());
        assertTrue(medicine.hasUnreadableDetails());
    }

    private static ReadingResult result(MedicineReading... readings) {
        return new ReadingResult(List.of(readings), null);
    }

    private static MedicineReading reading(Field<String> name, Field<String> dose, Field<Frequency> frequency,
            Field<String> instructions) {
        return new MedicineReading(name, dose, high("VO"), high(MedicineForm.PILL), frequency, high(5), instructions);
    }

    private static <T> Field<T> high(T value) {
        return new Field<>(value, Confidence.HIGH);
    }

    private static <T> Field<T> low(T value) {
        return new Field<>(value, Confidence.LOW);
    }
}
