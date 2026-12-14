package com.mediai.senior.domain.services;

import static com.mediai.senior.domain.Fixtures.MONDAY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.mediai.senior.domain.Fixtures;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.valueobjects.MedicineChange;
import com.mediai.senior.domain.valueobjects.MedicineComparison;

class MedicineMatcherTest {

    private final MedicineMatcher matcher = new MedicineMatcher();

    @ParameterizedTest
    @CsvSource({
            "Losartán, LOSARTAN 50 mg, true", "Losartán 50mg, Losartán 100 mg, true",
            "Acetaminofén x 500mg, acetaminofen, true", "Amoxicilina 250 mg/5 ml, Amoxicilina, true",
            "Losartán/HCT 50/12.5 mg, Losartan - HCT, true", "Insulina glargina 100 UI/ml, Insulina Glargina, true",
            "Timolol 0.5%, Timolol, true", "Omega 3 1000 mg, Omega 3, true",
            "Omega 3, Omega 6, false", "Vitamina B12, Vitamina B6, false", "Losartán, Metformina, false",
            "Losartán 50 mg, Losartán 50 mg / Hidroclorotiazida 12.5 mg, false", "500 mg, 850 mg, false" })
    void comparesNamesWithoutConcentration(String one, String other, boolean same) {
        assertEquals(same, matcher.sameMedicine(named("a", one), named("b", other)));
    }

    @ParameterizedTest
    @CsvSource({
            "Losartán 50mg, LOSARTAN 50 mg, true", "Losartán 50 mg, Losartán 100 mg, false",
            "Enalapril 12.5 mg, Enalapril 125 mg, false" })
    void sameTreatmentNeedsTheFullName(String one, String other, boolean same) {
        assertEquals(same, matcher.sameTreatment(named("a", one), named("b", other)));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "1 tab, 1 tableta, true", "500mg, 500 mg, true", "null, null, true",
            "1 tab, 2 tab, false", "1½ tab, 1¼ tab, false", "2.5 ml, 25 ml, false", "1 tab, null, false" })
    void sameTreatmentNeedsTheSameDose(String one, String other, boolean same) {
        assertEquals(same, matcher.sameTreatment(
                medicine("a", "X", one, 8, null, 5, ""), medicine("b", "X", other, 8, null, 5, "")));
    }

    @Test
    void sameTreatmentNeedsTheSameFrequencyAndDuration() {
        Medicine current = medicine("a", "X", "1 tab", 8, null, 5, "cada 8 horas");

        assertEquals(true, matcher.sameTreatment(current, medicine("b", "X", "1 tab", null, 3, 5, "3 veces al día")));
        assertEquals(false, matcher.sameTreatment(current, medicine("b", "X", "1 tab", 12, null, 5, "cada 12 horas")));
        assertEquals(false, matcher.sameTreatment(current, medicine("b", "X", "1 tab", 8, null, 7, "cada 8 horas")));
        assertEquals(false, matcher.sameTreatment(
                medicine("a", "X", "1 tab", null, null, 5, "lunes y jueves"),
                medicine("b", "X", "1 tab", null, null, 5, "lunes y viernes")));
    }

    @Test
    void theHourOfTheFirstDoseIsNotAChange() {
        Medicine morning = Fixtures.startingAt(MONDAY, named("a", "X"));
        Medicine evening = Fixtures.startingAt(MONDAY.plusHours(11), named("b", "X"));

        assertEquals(true, matcher.sameTreatment(morning, evening));
        assertEquals(true, matcher.sameTreatment(
                medicine("a", "X", "1 tab", 48, null, 5, "cada 48 horas"),
                medicine("b", "X", "1 tab", 48, null, 5, "cada 2 días")));
        assertEquals(false, matcher.sameTreatment(
                medicine("a", "X", "1 tab", 10, null, 5, "cada 10 horas"),
                medicine("b", "X", "1 tab", 12, null, 5, "cada 12 horas")));
    }

    @Test
    void aMedicineWithoutFirstDoseIsNotUnchanged() {
        Medicine current = medicine("old", "Ibuprofeno", "1 tab", 10, null, 5, "cada 10 horas").withStartDate(MONDAY);

        MedicineComparison result = compare(List.of(current),
                medicine("new", "Ibuprofeno", "1 tab", 10, null, 5, "cada 10 horas"));

        assertEquals(List.of("old"), ids(result.medicines()));
        assertEquals(List.of(), result.changes());
        assertEquals(Set.of(), result.unchangedIds());
    }

    @Test
    void identicalMedicineKeepsItsIdAndStartDate() {
        MedicineComparison result = compare(List.of(started("old", "Losartán 50 mg")), named("new", "Losartán 50 mg"));

        assertEquals(List.of(), result.changes());
        assertEquals("old", result.medicines().getFirst().id());
        assertEquals(MONDAY, result.medicines().getFirst().startDate());
        assertEquals(MONDAY, result.medicines().getFirst().firstDose());
        assertEquals(started("old", "Losartán 50 mg").hours(), result.medicines().getFirst().hours());
        assertEquals(Set.of("old"), result.unchangedIds());
    }

    @Test
    void changedMedicineKeepsOnlyItsIdAndRhythm() {
        MedicineComparison result = compare(List.of(started("old", "Losartán 50 mg")), named("new", "Losartán 100 mg"));
        Medicine changed = result.medicines().getFirst();

        assertEquals("old", changed.id());
        assertEquals("Losartán 100 mg", changed.name());
        assertNull(changed.startDate());
        assertEquals(MONDAY, changed.firstDose());
        assertEquals(List.of(new MedicineChange(List.of(started("old", "Losartán 50 mg")), List.of(changed))),
                result.changes());
        assertEquals(List.of(), result.medicinesWithoutChanges());
    }

    @Test
    void anotherFrequencyNeedsAnotherFirstDose() {
        Medicine changed = compare(List.of(started("old", "Losartán")),
                medicine("new", "Losartán", "1 tab", 12, null, 5, "cada 12 horas")).medicines().getFirst();

        assertEquals("old", changed.id());
        assertEquals(true, changed.needsFirstDose());
    }

    @Test
    void eachConcentrationFindsItsOwn() {
        MedicineComparison result = compare(
                List.of(started("old-50", "Losartán 50 mg"), started("old-100", "Losartán 100 mg")),
                named("new-100", "Losartán 100 mg"), named("new-50", "Losartán 50 mg"));

        assertEquals(List.of("old-100", "old-50"), ids(result.medicines()));
        assertEquals(List.of(), result.changes());
    }

    @Test
    void aChangeIsFirstSearchedByFullName() {
        MedicineComparison result = compare(
                List.of(started("old-100", "Losartán 100 mg"), started("old-50", "Losartán 50 mg")),
                medicine("new-50", "Losartán 50 mg", "2 tab", 8, null, 5, "cada 8 horas"));

        assertEquals(1, result.changes().size());
        assertEquals(List.of("old-50"), ids(result.changes().getFirst().current()));
    }

    @Test
    void anIdIsNeverRepeated() {
        MedicineComparison result = compare(List.of(started("old-50", "Losartán 50 mg")),
                named("new-100", "Losartán 100 mg"), named("new-50", "Losartán 50 mg"));
        assertEquals(List.of("new-100", "old-50"), ids(result.medicines()));

        result = compare(List.of(started("old-50", "Losartán 50 mg")),
                named("new-100", "Losartán 100 mg"), named("new-25", "Losartán 25 mg"));
        assertEquals(List.of("old-50", "new-25"), ids(result.medicines()));
        assertEquals(List.of("old-50", "new-25"), ids(result.changes().getFirst().updated()));
    }

    @Test
    void severalDosesOfAMedicineAreReplacedTogether() {
        MedicineComparison result = compare(
                List.of(started("morning", "Losartán 50 mg"), started("night", "Losartán 100 mg")),
                named("new", "Losartán 75 mg"));

        assertEquals(1, result.changes().size());
        assertEquals(List.of("morning", "night"), ids(result.changes().getFirst().current()));
    }

    @Test
    void theReplacedPrescriptionIsNotAChangeToAsk() {
        MedicineComparison result = matcher.compare(List.of(named("new", "Losartán 100 mg")),
                List.of(started("replaced", "Losartán 50 mg")), List.of(started("other", "Metformina")));

        assertEquals(List.of("replaced"), ids(result.medicines()));
        assertEquals(List.of(), result.changes());
    }

    @Test
    void eachEyeFindsItsOwn() {
        Medicine right = started("right", "Timolol").withDetails("VO", "ojo derecho");
        Medicine left = started("left", "Timolol").withDetails("VO", "ojo izquierdo");
        Medicine newLeft = named("new-left", "Timolol").withDetails("oral", "Ojo izquierdo.");
        Medicine newRight = named("new-right", "Timolol").withDetails("oral", "ojo derecho");

        MedicineComparison result = compare(List.of(right, left), newLeft, newRight);
        assertEquals(List.of("left", "right"), ids(result.medicines()));
        assertEquals(Set.of("left", "right"), result.unchangedIds());
        assertEquals(List.of(), result.changes());

        Medicine withoutEye = started("any", "Timolol");
        assertEquals(List.of("left"), ids(compare(List.of(withoutEye, left), newLeft).medicines()));
    }

    @Test
    void aBlurryCopyIsCompletedWithTheOriginal() {
        Medicine original = named("a", "Losartán").withDetails(null, "con comida");
        Medicine copy = named("b", "Losartán").withDetails("VO", null);

        Medicine merged = matcher.mergeIdentical(List.of(original, copy)).getFirst();

        assertEquals("VO", merged.route());
        assertEquals("con comida", merged.instructions());
    }

    @Test
    void mergesOnlyIdenticalMedicines() {
        assertEquals(List.of("a"), ids(matcher.mergeIdentical(
                List.of(named("a", "Losartán 50 mg"), named("b", "LOSARTAN 50mg")))));
        assertEquals(List.of("a", "b"), ids(matcher.mergeIdentical(
                List.of(named("a", "Losartán 50 mg"), named("b", "Losartán 100 mg")))));
    }

    private MedicineComparison compare(List<Medicine> inProgress, Medicine... newMedicines) {
        return matcher.compare(List.of(newMedicines), List.of(), inProgress);
    }

    private static List<String> ids(List<Medicine> medicines) {
        return medicines.stream().map(Medicine::id).toList();
    }

    private static Medicine named(String id, String name) {
        return medicine(id, name, "1 tab", 8, null, 5, "cada 8 horas");
    }

    private static Medicine started(String id, String name) {
        return Fixtures.startingAt(MONDAY, named(id, name)).withStartDate(MONDAY).withStatus(StatusEnum.ACTIVE);
    }

    private static Medicine medicine(String id, String name, String dose, Integer waitingTimeHours,
            Integer timesPerDay, Integer durationDays, String originalText) {
        return new Medicine(id, name, dose, "VO", MedicineForm.PILL, waitingTimeHours, timesPerDay, false,
                List.of(), List.of(), durationDays, null, null, null, StatusEnum.PENDING, originalText, false);
    }
}
