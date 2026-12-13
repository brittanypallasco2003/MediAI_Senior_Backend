package com.mediai.senior.domain.services;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Arma frases de menos de 20 palabras, con mayúscula inicial y punto final. */
final class ShortPhrases {

    private static final int MAX_WORDS = 19;

    private ShortPhrases() {
    }

    static List<String> phrases(Stream<String> sentences) {
        return sentences.flatMap(sentence -> split(sentence).stream()).filter(phrase -> !phrase.isEmpty()).toList();
    }

    /** "Losartán, Metformina y Omeprazol", o "e" si la última empieza con el sonido "i". */
    static String join(List<String> items) {
        if (items.size() < 2)
            return String.join("", items);
        String last = items.getLast();
        String and = normalize(last).matches("(i|hi(?!e)).*") ? " e " : " y ";
        return String.join(", ", items.subList(0, items.size() - 1)) + and + last;
    }

    /** Minúsculas y sin tildes, para comparar textos escritos de distintas formas. */
    static String normalize(String text) {
        return Normalizer.normalize(text.strip().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
    }

    static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /** Garantiza el límite de palabras aunque la receta traiga un texto largo. */
    private static List<String> split(String sentence) {
        List<String> words = Arrays.asList(sentence.strip().split("\\s+"));
        List<String> phrases = new ArrayList<>();
        int start = 0;
        while (words.size() - start > MAX_WORDS) {
            int end = cut(words, start);
            phrases.add(asPhrase(words.subList(start, end)));
            start = end;
        }
        phrases.add(asPhrase(words.subList(start, words.size())));
        return phrases;
    }

    /** Corta en el último signo de puntuación; si no hay, evita separar un número de su unidad. */
    private static int cut(List<String> words, int start) {
        int limit = start + MAX_WORDS;
        for (int end = limit; end > start + 1; end--)
            if (words.get(end - 1).matches(".*[,;.:]"))
                return end;
        int end = limit;
        while (end > start + 1 && words.get(end - 1).matches("\\d.*"))
            end--;
        return end;
    }

    private static String asPhrase(List<String> words) {
        String text = String.join(" ", words).replaceFirst("[\\s,;.:]+$", "");
        return text.isEmpty() ? "" : text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1) + ".";
    }
}
