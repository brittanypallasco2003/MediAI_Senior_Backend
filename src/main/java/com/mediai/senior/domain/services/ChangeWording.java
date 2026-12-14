package com.mediai.senior.domain.services;

import static com.mediai.senior.domain.services.MedicineWording.everydayDose;
import static com.mediai.senior.domain.services.MedicineWording.verb;
import static com.mediai.senior.domain.services.ShortPhrases.isBlank;
import static com.mediai.senior.domain.services.ShortPhrases.join;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Stream;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.valueobjects.MedicineChange;

/// Al contar un cambio, solo se menciona lo que es distinto.
record ChangeWording(MedicineChange change, boolean name, boolean dose, boolean frequency, boolean duration,
        boolean route, boolean instructions) {

    static ChangeWording of(MedicineChange change) {
        return new ChangeWording(change,
                differs(change, MedicineMatcher::sameFullName),
                differs(change, MedicineMatcher::sameDose),
                differs(change, MedicineMatcher::sameFrequency),
                differs(change, MedicineMatcher::sameDuration),
                differs(change, MedicineMatcher::compatibleRoute),
                differs(change, MedicineMatcher::compatibleInstructions));
    }

    /// La concentración del nombre, como 50 o 100 mg, también es parte de la dosis.
    boolean onlyDose() {
        return !frequency && !duration && !route && !instructions;
    }

    /// "Usted ya usa una gota de Timolol", "Indicación: ojo derecho".
    List<String> before() {
        String taking = verb(change.current().getFirst()).equals("Tome") ? "toma " : "usa ";
        List<String> sentences = new ArrayList<>(List.of("Usted ya " + taking + describeAll(change.current(), true)));
        sentences.addAll(routes(change.current()));
        instructions(change.current()).forEach(text -> sentences.add("Indicación: " + text));
        return sentences;
    }

    /// "La receta nueva dice 2 pastillas". El nombre solo se repite si cambió.
    List<String> after() {
        String main = describeAll(change.updated(), name);
        List<String> routes = routes(change.updated());
        List<String> instructions = instructions(change.updated());
        if (main.isEmpty() && routes.isEmpty())
            return instructions.stream().map(text -> "La receta nueva dice: " + text).toList();

        List<String> sentences = new ArrayList<>();
        if (!main.isEmpty())
            sentences.add("La receta nueva dice " + main);
        routes.forEach(text -> sentences.add(sentences.isEmpty()
                ? "La receta nueva dice: " + text.substring(0, 1).toLowerCase(Locale.ROOT) + text.substring(1)
                : text));
        instructions.forEach(text -> sentences.add("Indicación: " + text));
        return sentences;
    }

    private List<String> routes(List<Medicine> medicines) {
        return route ? distinct(medicines, Medicine::route).map(MedicineWording::routePhrase).distinct().toList()
                : List.of();
    }

    private List<String> instructions(List<Medicine> medicines) {
        return instructions ? distinct(medicines, Medicine::instructions).toList() : List.of();
    }

    private static Stream<String> distinct(List<Medicine> medicines, Function<Medicine, String> detail) {
        return medicines.stream().map(detail).filter(text -> !isBlank(text)).distinct();
    }

    private String describeAll(List<Medicine> medicines, boolean withName) {
        return join(medicines.stream().map(medicine -> describe(medicine, withName)).distinct().toList());
    }

    private String describe(Medicine medicine, boolean withName) {
        List<String> parts = new ArrayList<>();
        if (isBlank(medicine.dose())) {
            if (withName)
                parts.add(medicine.name());
            if (dose)
                parts.add("sin cantidad escrita");
        } else if (withName) {
            parts.add(everydayDose(medicine.dose()) + " de " + medicine.name());
        } else if (dose) {
            parts.add(everydayDose(medicine.dose()));
        }
        if (frequency)
            parts.add(frequencyOf(medicine));
        if (duration)
            parts.add(durationOf(medicine));
        return String.join(" ", parts);
    }

    private static String frequencyOf(Medicine medicine) {
        if (medicine.followsMeals())
            return join(medicine.mealMoments().stream().map(MealMoment::phrase).toList());
        OptionalInt interval = medicine.clockInterval();
        if (interval.isEmpty())
            return isBlank(medicine.originalText()) ? "sin horario escrito" : medicine.originalText();
        return switch (interval.getAsInt()) {
            case 1 -> "cada hora";
            case 24 -> "una vez al día";
            default -> "cada " + interval.getAsInt() + " horas";
        };
    }

    private static String durationOf(Medicine medicine) {
        if (medicine.durationDays() == null)
            return "sin fecha final";
        return medicine.durationDays() == 1 ? "por un día" : "por " + medicine.durationDays() + " días";
    }

    private static boolean differs(MedicineChange change, BiPredicate<Medicine, Medicine> same) {
        List<Medicine> all = Stream.concat(change.current().stream(), change.updated().stream()).toList();
        return all.stream().anyMatch(one -> all.stream().anyMatch(other -> !same.test(one, other)));
    }
}
