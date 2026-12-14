package com.mediai.senior.domain.services;

import static com.mediai.senior.domain.Fixtures.MONDAY;
import static com.mediai.senior.domain.Fixtures.active;
import static com.mediai.senior.domain.Fixtures.detailed;
import static com.mediai.senior.domain.Fixtures.every;
import static com.mediai.senior.domain.Fixtures.medicine;
import static com.mediai.senior.domain.Fixtures.startingAt;
import static com.mediai.senior.domain.Fixtures.timesPerDay;
import static com.mediai.senior.domain.Fixtures.withMeals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.valueobjects.MedicineChange;
import com.mediai.senior.domain.valueobjects.ProcessStep;
import com.mediai.senior.domain.valueobjects.ReadingResult.IllegibleReason;

class PhraseBuilderTest {

    private final PhraseBuilder builder = new PhraseBuilder();
    private final DoseScheduleCalculator calculator = new DoseScheduleCalculator();

    @Test
    void summaryNamesEveryMedicine() {
        assertEquals(List.of("Encontré 3 medicinas: Losartán, Metformina y Omeprazol."),
                builder.found(List.of(named("Losartán"), named("Metformina"), named("Omeprazol"))));
        assertEquals(List.of("Encontré una medicina: Losartán."), builder.found(List.of(named("Losartán"))));
        assertEquals(List.of("Encontré 2 medicinas: Losartán e Ibuprofeno."),
                builder.found(List.of(named("Losartán"), named("Ibuprofeno"))));
    }

    @Test
    void stepSaysWhatHowMuchWhenAndUntil() {
        assertEquals(List.of(
                "Tome una pastilla de Losartán.",
                "A las 6 de la mañana, 2 de la tarde y 10 de la noche.",
                "Hasta el sábado 19 de diciembre."), phrasesOf(every(8, 5)));
    }

    @Test
    void mealsAreSaidInsteadOfHours() {
        assertEquals("Con el desayuno y con la cena.",
                phrasesOf(withMeals(2, MealMoment.BREAKFAST, MealMoment.DINNER)).get(1));
        assertEquals("Antes del desayuno.", phrasesOf(withMeals(1, MealMoment.BEFORE_BREAKFAST)).get(1));
    }

    @Test
    void frequencyThatCannotBeCalculatedIsReadAsWritten() {
        assertEquals("La receta dice: cada 48 horas.", phrasesOf(every(48, 5)).get(1));
        assertEquals("La receta dice: 5 veces al día.", phrasesOf(timesPerDay(5)).get(1));
        assertEquals("La receta dice: cada 8 horas si hay dolor.", phrasesOf(
                medicine("Acetaminofén", 8, null, true, List.of(), 5, "cada 8 horas si hay dolor")).get(1));
    }

    @Test
    void missingDataSuggestsAskingThePharmacist() {
        Medicine incomplete = medicine("Losartán", null, null, false, List.of(), null, null);

        assertEquals(List.of("Tome una pastilla de Losartán.", "No encontré el horario y la fecha final.",
                "Pregunte a su farmacéutico."), phrasesOf(incomplete));
    }

    @Test
    void medicinesThatAreNotSwallowedAreUsed() {
        List<String> phrases = phrasesOf(detailed("2 gotas", "vía oftálmica", MedicineForm.DROPS, "agitar", false));

        assertEquals("Use 2 gotas de Timolol.", phrases.get(0));
        assertEquals("Es para los ojos.", phrases.get(1));
        assertEquals("Indicación: agitar.", phrases.get(3));
        assertEquals("Use 1 aplicación de Timolol.",
                phrasesOf(detailed("1 aplicación", null, MedicineForm.CREAM, null, false)).getFirst());
    }

    @Test
    void unreadableDetailIsAnnounced() {
        List<String> phrases = phrasesOf(detailed("1 tab", "oral", MedicineForm.PILL, null, true));

        assertEquals(List.of("Hay un detalle que no pude leer bien.", "Pregunte a su farmacéutico."),
                phrases.subList(phrases.size() - 2, phrases.size()));
    }

    @ParameterizedTest
    @CsvSource({
            "1 tab, una pastilla", "2 tabletas, 2 pastillas", "1/2 tab., media pastilla", "½ tableta, media pastilla",
            "1 cápsula, una cápsula", "10 ml, 10 mililitros", "1 ml, un mililitro", "500mg, 500 miligramos",
            "2.5 ml, 2.5 mililitros", "1 cdta, una cucharadita", "1 cda, una cucharada",
            "1 1/2 tab, 1 1/2 tab", "1 tab (500 mg), 1 tab (500 mg)", "3 zzz, 3 zzz" })
    void doseUsesEverydayWordsOnlyWhenItIsSimple(String written, String spoken) {
        assertEquals("Tome " + spoken + " de Timolol.",
                phrasesOf(detailed(written, "oral", MedicineForm.PILL, null, false)).getFirst());
    }

    @Test
    void stepsAreNumberedAndSkipFinishedMedicines() {
        Prescription prescription = active(every(8, 2), withMeals(1, MealMoment.LUNCH));

        List<ProcessStep> firstDay = builder.steps(List.of(prescription), MONDAY.toLocalDate());
        List<ProcessStep> fourthDay = builder.steps(List.of(prescription), MONDAY.toLocalDate().plusDays(3));

        assertEquals(List.of(1, 2), firstDay.stream().map(ProcessStep::stepNumber).toList());
        assertEquals(2, firstDay.getFirst().totalSteps());
        assertEquals(List.of("id-Metformina"), fourthDay.stream().map(ProcessStep::medicineId).toList());
        assertEquals(1, fourthDay.getFirst().totalSteps());
    }

    @Test
    void saysWhatIsDueNow() {
        Prescription prescription = active(every(8, 5), withMeals(1, MealMoment.LUNCH));

        assertEquals(List.of("Ahora tome una pastilla de Losartán, a las 2 de la tarde."),
                builder.dueNow(calculator.dosesInWindow(List.of(prescription), at(14, 14, 10))));
        assertEquals(List.of("Ahora tome una pastilla de Metformina, con el almuerzo."),
                builder.dueNow(calculator.dosesInWindow(List.of(prescription), at(14, 12, 10))));
    }

    @Test
    void saysTheNextDoseWhenNothingIsDue() {
        Prescription prescription = active(every(12, 5), medicine("Metformina", 12, null, false, List.of(), 5, ""));

        assertEquals(List.of("Ahora no le toca ninguna medicina con hora fija.",
                "Después le toca Losartán, mañana a las 6 de la mañana.",
                "Después le toca Metformina, mañana a las 6 de la mañana."), next(prescription, at(14, 20, 0)));
        assertEquals("Después le toca Losartán, a las 6 de la tarde.", next(prescription, at(14, 10, 0)).get(1));
    }

    @Test
    void midnightDoseIsNotCalledTomorrow() {
        assertEquals("Después le toca Losartán, a las 12 de la noche.",
                next(active(timesPerDay(4)), at(14, 22, 0)).get(1));
    }

    @Test
    void aDoseInSeveralDaysSaysItsDate() {
        Prescription prescription = active(startingAt(at(14, 9, 20), every(48, 5)));

        assertEquals("Después le toca Losartán, el miércoles 16 de diciembre a las 9 y 20 de la mañana.",
                next(prescription, at(14, 11, 0)).get(1));
        assertEquals("Después le toca Losartán, mañana a las 9 y 20 de la mañana.",
                next(prescription, at(15, 11, 0)).get(1));
    }

    @Test
    void asksOnceForTheFirstDoseOfAllTheMedicines() {
        assertEquals(List.of("¿Cuándo toma la primera dosis de Amoxicilina y Paracetamol?"),
                builder.askFirstDose(List.of(named("Amoxicilina"), named("Paracetamol"))));
        assertEquals(List.of("¿Cuándo usa la primera dosis de Timolol?"),
                builder.askFirstDose(List.of(detailed("1 gota", "oftálmica", MedicineForm.DROPS, null, false))));
    }

    @Test
    void medicinesWithoutFixedMomentsAreNotForgotten() {
        assertEquals(List.of("Losartán no tiene hora fija.", "La receta dice: cada 48 horas."),
                builder.withoutFixedMoments(List.of(every(48, 5), withMeals(1, MealMoment.LUNCH))));
    }

    @Test
    void aChangeSaysOnlyWhatIsDifferent() {
        assertEquals(List.of("Usted ya toma una pastilla de Losartán cada 8 horas.",
                "La receta nueva dice una vez al día.", "¿Su médico le hizo este cambio?"),
                builder.askChange(List.of(change(every(8, 5), every(24, 5)))));
        assertEquals(List.of("Usted ya toma una pastilla de Losartán cada 10 horas.",
                "La receta nueva dice cada 48 horas.", "¿Su médico le hizo este cambio?"),
                builder.askChange(List.of(change(startingAt(MONDAY, every(10, 5)), every(48, 5)))));
        assertEquals(List.of("Usted ya toma una pastilla de Losartán por 5 días.",
                "La receta nueva dice sin fecha final.", "¿Su médico le hizo este cambio?"),
                builder.askChange(List.of(change(every(8, 5), every(8, null)))));
        assertEquals(List.of("Usted ya usa 2 gotas de Timolol.", "La receta nueva dice una gota.",
                "¿Su médico le cambió la dosis?"),
                builder.askChange(List.of(change(detailed("2 gotas", "oftálmica", MedicineForm.DROPS, null, false),
                        detailed("1 gota", "oftálmica", MedicineForm.DROPS, null, false)))));
    }

    @Test
    void aChangedDoseAlsoSaysTheChangedDetails() {
        assertEquals(List.of("Usted ya usa una gota de Timolol.", "Es para los ojos.", "Indicación: de noche.",
                "La receta nueva dice 2 gotas.", "Es para los oídos.", "Indicación: de día.",
                "¿Su médico le hizo este cambio?"),
                builder.askChange(List.of(change(
                        detailed("1 gota", "oftálmica", MedicineForm.DROPS, "de noche", false),
                        detailed("2 gotas", "ótica", MedicineForm.DROPS, "de día", false)))));
    }

    @Test
    void aMissingDoseIsSaidInTheQuestion() {
        Medicine written = detailed("1 tab", "oral", MedicineForm.PILL, null, false);
        Medicine missing = detailed(null, "oral", MedicineForm.PILL, null, false);

        assertEquals("La receta nueva dice sin cantidad escrita.",
                builder.askChange(List.of(change(written, missing))).get(1));
        assertEquals("Usted ya toma Timolol sin cantidad escrita.",
                builder.askChange(List.of(change(missing, written))).getFirst());
    }

    @ParameterizedTest
    @EnumSource(IllegibleReason.class)
    void everyReasonAsksForAnotherPhoto(IllegibleReason reason) {
        assertEquals("Por favor, tome la foto otra vez.", builder.retakePhoto(reason).getLast());
    }

    @Test
    void phrasesAlwaysHaveFewerThanTwentyWords() {
        String longText = "tomar con abundante agua y reposar cada 48 horas sin acostarse ".repeat(6);
        List<Medicine> medicines = List.of(
                timesPerDay(4), timesPerDay(6), timesPerDay(24),
                withMeals(null, MealMoment.values()),
                medicine(longText, 48, null, false, List.of(), null, longText),
                detailed(longText, longText, MedicineForm.OTHER, longText, true));

        for (Medicine medicine : medicines)
            assertShort(phrasesOf(medicine));
        assertShort(builder.found(medicines));
        assertShort(builder.withoutFixedMoments(medicines));
        assertShort(builder.askChange(List.of(new MedicineChange(medicines, medicines.reversed()))));
        assertShort(builder.keptCurrent(List.of(new MedicineChange(medicines, medicines)), true));
    }

    @Test
    void splittingALongTextKeepsEveryWord() {
        String text = "no tomar con leche, esperar dos horas; si olvida una toma no duplicar la dosis siguiente "
                + "y llamar al consultorio lo antes posible";
        List<String> phrases = phrasesOf(detailed("1 tab", "oral", MedicineForm.PILL, text, false));

        String spoken = String.join(" ", phrases).toLowerCase().replaceAll("[.,;:]", "");
        assertTrue(spoken.contains(text.replaceAll("[.,;:]", "")), spoken);
    }

    private static MedicineChange change(Medicine current, Medicine updated) {
        return new MedicineChange(List.of(current), List.of(updated));
    }

    private static Medicine named(String name) {
        return medicine(name, 8, null, false, List.of(), 5, "cada 8 horas");
    }

    private List<String> phrasesOf(Medicine medicine) {
        return builder.steps(List.of(active(medicine)), MONDAY.toLocalDate()).getFirst().phrases();
    }

    private List<String> next(Prescription prescription, LocalDateTime now) {
        return builder.nothingNow(calculator.upcomingDoses(List.of(prescription), now), now);
    }

    private static LocalDateTime at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 12, day, hour, minute);
    }

    private static void assertShort(List<String> phrases) {
        for (String phrase : phrases)
            assertTrue(phrase.split("\\s+").length < 20, phrase);
    }
}
