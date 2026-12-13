package com.mediai.senior.domain.services;

import static com.mediai.senior.domain.services.ShortPhrases.isBlank;
import static com.mediai.senior.domain.services.ShortPhrases.normalize;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.models.Medicine;

/** Traduce la dosis y la vía de la receta a palabras cotidianas: "1 tab" es "una pastilla". */
final class MedicineWording {

    /** Las abreviaturas van en minúsculas y sin tildes. */
    private enum Unit {
        PILL("pastilla", "pastillas", true,
                "tab", "tabs", "tableta", "tabletas", "comprimido", "comprimidos", "pastilla", "pastillas"),
        CAPSULE("cápsula", "cápsulas", true, "cap", "caps", "capsula", "capsulas"),
        DROP("gota", "gotas", true, "gt", "gts", "gota", "gotas"),
        SPOON("cucharada", "cucharadas", true, "cda", "cucharada", "cucharadas"),
        TEASPOON("cucharadita", "cucharaditas", true, "cdta", "cucharadita", "cucharaditas"),
        AMPOULE("ampolla", "ampollas", true, "amp", "ampolla", "ampollas"),
        PUFF("inhalación", "inhalaciones", true, "puff", "puffs", "inhalacion", "inhalaciones"),
        MILLILITER("mililitro", "mililitros", false, "ml", "cc", "mililitro", "mililitros"),
        MILLIGRAM("miligramo", "miligramos", false, "mg", "miligramo", "miligramos"),
        MICROGRAM("microgramo", "microgramos", false, "mcg", "microgramo", "microgramos"),
        GRAM("gramo", "gramos", false, "g", "gr", "gramo", "gramos");

        private static final Map<String, Unit> BY_ABBREVIATION = new HashMap<>();

        static {
            for (Unit unit : values())
                for (String abbreviation : unit.abbreviations)
                    BY_ABBREVIATION.put(abbreviation, unit);
        }

        private final String singular;
        private final String plural;
        private final boolean feminine;
        private final String[] abbreviations;

        Unit(String singular, String plural, boolean feminine, String... abbreviations) {
            this.singular = singular;
            this.plural = plural;
            this.feminine = feminine;
            this.abbreviations = abbreviations;
        }
    }

    /** Solo cantidades simples, como "1 tab". Cualquier otra dosis se lee tal como está escrita. */
    private static final Pattern SIMPLE_DOSE =
            Pattern.compile("(1/2|½|media|medio|una|un|\\d+(?:[.,]\\d+)?)\\s*([a-z]+)\\.?");

    private static final Set<String> ORAL_ROUTES = Set.of("oral", "vo", "v.o.", "boca", "por la boca");

    private static final Map<String, String> ROUTE_PHRASES = Map.ofEntries(
            Map.entry("oftalmica", "Es para los ojos."), Map.entry("ocular", "Es para los ojos."),
            Map.entry("otica", "Es para los oídos."),
            Map.entry("nasal", "Es para la nariz."),
            Map.entry("topica", "Es para la piel."), Map.entry("cutanea", "Es para la piel."),
            Map.entry("inhalada", "Es para inhalar."), Map.entry("inhalatoria", "Es para inhalar."),
            Map.entry("sublingual", "Va debajo de la lengua."), Map.entry("sl", "Va debajo de la lengua."),
            Map.entry("intramuscular", "Es una inyección."), Map.entry("im", "Es una inyección."),
            Map.entry("subcutanea", "Es una inyección."), Map.entry("sc", "Es una inyección."),
            Map.entry("intravenosa", "Es una inyección."), Map.entry("iv", "Es una inyección."));

    private static final Set<MedicineForm> SWALLOWED_FORMS =
            EnumSet.of(MedicineForm.PILL, MedicineForm.CAPSULE, MedicineForm.SYRUP);

    private MedicineWording() {
    }

    /** "Tome" solo si se traga; unas gotas para los ojos o una crema se "usan". */
    static String verb(Medicine medicine) {
        boolean swallowed = isBlank(medicine.route())
                ? SWALLOWED_FORMS.contains(medicine.form())
                : isOral(medicine.route());
        return swallowed ? "Tome" : "Use";
    }

    static String everydayDose(String dose) {
        Matcher matcher = SIMPLE_DOSE.matcher(normalize(dose));
        if (!matcher.matches() || !Unit.BY_ABBREVIATION.containsKey(matcher.group(2)))
            return dose.strip();

        Unit unit = Unit.BY_ABBREVIATION.get(matcher.group(2));
        String amount = matcher.group(1);
        return switch (amount) {
            case "1", "un", "una" -> (unit.feminine ? "una " : "un ") + unit.singular;
            case "1/2", "½", "media", "medio" -> (unit.feminine ? "media " : "medio ") + unit.singular;
            default -> amount + " " + unit.plural;
        };
    }

    static boolean isOral(String route) {
        return ORAL_ROUTES.contains(routeKey(route));
    }

    static String routePhrase(String route) {
        return ROUTE_PHRASES.getOrDefault(routeKey(route), "Vía " + routeKey(route));
    }

    private static String routeKey(String route) {
        return normalize(route).replaceFirst("^via\\s+", "");
    }
}
