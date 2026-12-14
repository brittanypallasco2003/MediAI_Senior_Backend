package com.mediai.senior.infrastructure.adapters.output.bedrock;

import java.text.Normalizer;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mediai.senior.domain.enums.MealMoment;

/**
 * Las líneas de una medicina, copiadas tal como están escritas. El modelo transcribe bien, pero se
 * equivoca al interpretar: convirtió "1 semana" en 1 día. Aquí se calcula o se comprueba con el texto.
 */
final class WrittenText {

    private static final List<String> NUMBERS = List.of("cero", "un", "dos", "tres", "cuatro", "cinco", "seis",
            "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince");
    private static final String NUMBER = "(\\d+|una|" + String.join("|", NUMBERS) + ")";

    private static final Pattern DURATION = Pattern.compile("\\b" + NUMBER + " (dia|semana|mes)(?:e?s)?\\b");
    /** "cada 6 a 8 horas" no coincide: un rango no tiene un número único. */
    private static final Pattern EVERY = Pattern.compile("\\bcada " + NUMBER + " (hora|h|dia)s?\\b");
    private static final Pattern TIMES = Pattern.compile("\\b" + NUMBER + " (?:vez|veces) (?:al|por) dia\\b");
    private static final Pattern AS_NEEDED = Pattern.compile(
            "\\bsi (hay|tiene|presenta|siente|persiste|es necesario|necesita)\\b|\\ben caso de\\b|\\bcuando (haya|tenga|sienta)\\b"
                    + "|\\b(segun|a) necesidad\\b");
    /** Donde termina la condición: "si hay dolor, por 5 días". */
    private static final Pattern END_OF_CONDITION = Pattern.compile(
            "[,;()]|\\.(?= |$)| (?=(?:cada|tomar|tome|via|durante|maximo)\\b|por " + NUMBER + "\\b)");

    private static final Pattern OPEN_ENDED = Pattern.compile(
            "\\b(continuo|continua|permanente|indefinido|indefinida|hasta (terminar|nueva orden))\\b");

    /** Tal como está escrito, con tildes y mayúsculas, en una sola línea. */
    private final String original;
    private final String text;

    WrittenText(String text) {
        this.original = text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFC)
                .replaceAll("\\s+", " ")
                .strip();
        this.text = normalize(original);
    }

    private static String normalize(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .strip();
    }

    boolean isEmpty() {
        return text.isEmpty();
    }

    boolean contains(String value) {
        return text.contains(normalize(value));
    }

    /** Escribe a propósito que no hay fecha final. */
    boolean isOpenEnded() {
        return OPEN_ENDED.matcher(text).find();
    }

    /** null si no hay una duración que se pueda convertir con seguridad. */
    Integer days() {
        Matcher match = DURATION.matcher(text);
        if (!match.find())
            return null;
        int days = number(match.group(1)) * switch (match.group(2)) {
            case "semana" -> 7;
            case "mes" -> 30;
            default -> 1;
        };
        return days > 0 && !match.find() ? days : null;
    }

    /** null si no dice "cada N horas" ni "cada N días". */
    Integer everyHours() {
        Matcher match = EVERY.matcher(text);
        return match.find() ? number(match.group(1)) * (match.group(2).equals("dia") ? 24 : 1) : null;
    }

    Integer timesPerDay() {
        Matcher match = TIMES.matcher(text);
        return match.find() ? Integer.valueOf(number(match.group(1))) : null;
    }

    boolean isAsNeeded() {
        return AS_NEEDED.matcher(text).find();
    }

    /** La condición copiada tal como está escrita, como "si hay dolor". null si no hay ninguna. */
    String condition() {
        Matcher start = AS_NEEDED.matcher(text);
        if (!start.find())
            return null;
        Matcher end = END_OF_CONDITION.matcher(text);
        int last = end.find(start.end()) ? end.start() : text.length();
        // Quitar tildes no cambia el largo del español; con otro alfabeto se usa el texto ya normalizado.
        return (original.length() == text.length() ? original : text).substring(start.start(), last).strip();
    }

    /** Las comidas escritas son las mismas que se leyeron: ni falta ni sobra ninguna. */
    boolean mentionsTheSameMeals(List<MealMoment> moments) {
        Set<Meal> read = EnumSet.noneOf(Meal.class);
        moments.forEach(moment -> read.add(Meal.of(moment)));
        Set<Meal> written = EnumSet.noneOf(Meal.class);
        for (Meal meal : Meal.values())
            if (meal.word.matcher(text).find())
                written.add(meal);
        return read.equals(written);
    }

    private static int number(String word) {
        if (Character.isDigit(word.charAt(0)))
            return word.length() > 3 ? 0 : Integer.parseInt(word);
        return word.equals("una") ? 1 : NUMBERS.indexOf(word);
    }

    private enum Meal {
        FASTING("ayunas?"),
        BREAKFAST("desayun\\w*"),
        LUNCH("almuerzo|almorzar"),
        DINNER("cena|cenar"),
        BEDTIME("dormir|acostarse");

        private final Pattern word;

        Meal(String word) {
            this.word = Pattern.compile("\\b(" + word + ")\\b");
        }

        private static Meal of(MealMoment moment) {
            return switch (moment) {
                case FASTING -> FASTING;
                case BEFORE_BREAKFAST, BREAKFAST, AFTER_BREAKFAST -> BREAKFAST;
                case BEFORE_LUNCH, LUNCH, AFTER_LUNCH -> LUNCH;
                case BEFORE_DINNER, DINNER, AFTER_DINNER -> DINNER;
                case BEDTIME -> BEDTIME;
            };
        }
    }
}
