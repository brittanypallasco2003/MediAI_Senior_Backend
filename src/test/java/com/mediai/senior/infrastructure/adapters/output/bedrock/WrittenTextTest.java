package com.mediai.senior.infrastructure.adapters.output.bedrock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.mediai.senior.domain.enums.MealMoment;

class WrittenTextTest {

    @Test
    void convertsDurations() {
        assertEquals(5, new WrittenText("por 5 días").days());
        assertEquals(7, new WrittenText("Por una semana").days());
        assertEquals(14, new WrittenText("dos semanas").days());
        assertEquals(30, new WrittenText("1 mes").days());
        assertEquals(90, new WrittenText("Duración: 3 MESES").days());
    }

    @Test
    void doesNotGuessADuration() {
        assertNull(new WrittenText("hasta terminar").days());
        assertNull(new WrittenText("5 días o 1 semana").days(), "Dos duraciones: no se sabe cuál");
        assertNull(new WrittenText("0 días").days());
        assertNull(new WrittenText("20261213 días").days());
        assertNull(new WrittenText(null).days());
    }

    @Test
    void recognizesATreatmentWithoutAnEnd() {
        assertTrue(new WrittenText("Tratamiento continuo").isOpenEnded());
        assertFalse(new WrittenText("por 5 días").isOpenEnded());
    }

    @Test
    void findsTheFrequency() {
        assertEquals(8, new WrittenText("1 tableta cada 8 horas por 7 días").everyHours());
        assertEquals(8, new WrittenText("cada ocho horas").everyHours());
        assertEquals(48, new WrittenText("1 cápsula cada 2 días").everyHours());
        assertEquals(3, new WrittenText("tres veces al día").timesPerDay());
        assertNull(new WrittenText("cada 6 a 8 horas").everyHours());
        assertNull(new WrittenText("con la cena").timesPerDay());
    }

    @Test
    void comparesTheMeals() {
        WrittenText text = new WrittenText("con el desayuno y después de la cena");
        assertTrue(text.mentionsTheSameMeals(List.of(MealMoment.BREAKFAST, MealMoment.AFTER_DINNER)));
        assertFalse(text.mentionsTheSameMeals(List.of(MealMoment.BREAKFAST)), "Falta la cena");
        assertFalse(new WrittenText("cada 8 horas").mentionsTheSameMeals(List.of(MealMoment.LUNCH)), "Sobra");
        assertTrue(new WrittenText("después de las comidas").mentionsTheSameMeals(List.of()));
    }

    @Test
    void noticesWhenItIsOnlyForASymptom() {
        assertTrue(new WrittenText("cada 6 horas si hay dolor").isAsNeeded());
        assertTrue(new WrittenText("En caso de fiebre").isAsNeeded());
        assertFalse(new WrittenText("cada 6 horas").isAsNeeded());
    }

    @Test
    void copiesTheConditionAsWritten() {
        assertEquals("si hay dolor", new WrittenText("Tomar 2 tabletas cada 6 horas si hay dolor, por 5 días").condition());
        assertEquals("si hay dolor", new WrittenText("cada 6 horas si hay dolor\nVía oral").condition());
        assertEquals("Según necesidad", new WrittenText("Según necesidad").condition());
        assertEquals("en caso de fiebre mayor de 38.5", new WrittenText("en caso de fiebre mayor de 38.5 por tres días").condition());
        assertNull(new WrittenText("cada 6 horas").condition());
    }
}
