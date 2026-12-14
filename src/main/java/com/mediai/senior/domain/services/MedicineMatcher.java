package com.mediai.senior.domain.services;

import static com.mediai.senior.domain.services.MedicineWording.everydayDose;
import static com.mediai.senior.domain.services.MedicineWording.routePhrase;
import static com.mediai.senior.domain.services.ShortPhrases.isBlank;
import static com.mediai.senior.domain.services.ShortPhrases.normalize;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.valueobjects.MedicineChange;
import com.mediai.senior.domain.valueobjects.MedicineComparison;

/// Reconoce si una medicina de la receta nueva ya se está tomando, para no activarla dos veces.
public final class MedicineMatcher {

    private static final String AMOUNT = "\\d+(?:[.,]\\d+)*";
    private static final String UNIT = "(?:mg|mcg|[µμ]g|g|gr|ml|ui|iu|meq|%|miligramos?|microgramos?|gramos?"
            + "|mililitros?|unidades)(?![\\p{L}\\d])";

    /// "50 mg", "50/12.5 mg" o "250 mg/5 ml". Un número sin unidad, como en "Omega 3", es del nombre.
    private static final Pattern CONCENTRATION = Pattern.compile("(?:\\bx\\s*|(?<![\\p{L}\\d]))" + AMOUNT
            + "(?:\\s*[/+-]\\s*" + AMOUNT + ")*\\s*" + UNIT
            + "(?:\\s*/\\s*(?:" + AMOUNT + ")?\\s*" + UNIT + ")?");

    /// "LOSARTAN 50 mg" y "Losartán" son la misma medicina.
    public boolean sameMedicine(Medicine one, Medicine other) {
        return baseName(one).equals(baseName(other));
    }

    /// No incluye la vía ni las indicaciones.
    public boolean sameTreatment(Medicine one, Medicine other) {
        return sameFullName(one, other)
                && sameDose(one, other)
                && sameFrequency(one, other)
                && sameDuration(one, other);
    }

    static boolean sameFullName(Medicine one, Medicine other) {
        return fullName(one).equals(fullName(other));
    }

    static boolean sameDose(Medicine one, Medicine other) {
        return dose(one).equals(dose(other));
    }

    static boolean sameDuration(Medicine one, Medicine other) {
        return Objects.equals(one.durationDays(), other.durationDays());
    }

    /// Una medicina que ya se toma conserva su id, para que una toma marcada no se vuelva a pedir. Su plazo
    /// solo empieza de nuevo si cambió el nombre, la dosis, la frecuencia o la duración.
    ///
    /// La concentración se ignora solo al final, para no confundir la de 50 mg con la de 100 mg.
    ///
    /// @param replaced las de la receta que el usuario eligió cambiar: sus cambios no se preguntan
    /// @param others   las demás medicinas en curso
    public MedicineComparison compare(List<Medicine> newMedicines, List<Medicine> replaced, List<Medicine> others) {
        List<Medicine> result = new ArrayList<>(newMedicines);
        List<Medicine> fromReplaced = new ArrayList<>(replaced);
        List<Medicine> fromOthers = new ArrayList<>(others);

        Set<String> unmatched = new HashSet<>(result.stream().map(Medicine::id).toList());
        Set<String> unchanged = new HashSet<>();
        // Primero las que dicen lo mismo: así, la del ojo izquierdo no se une a otra sin indicaciones.
        for (BiPredicate<Medicine, Medicine> sameDetails : List.<BiPredicate<Medicine, Medicine>>of(
                MedicineMatcher::equalDetails, MedicineMatcher::compatibleDetails))
            result.replaceAll(medicine -> {
                if (!unmatched.contains(medicine.id()))
                    return medicine;
                Optional<Medicine> identical = takeIdentical(fromReplaced, medicine, sameDetails)
                        .or(() -> takeIdentical(fromOthers, medicine, sameDetails));
                if (identical.isEmpty())
                    return medicine;
                Medicine current = identical.get();
                unmatched.remove(medicine.id());
                // Sin primera toma, guardarla otra vez es la forma de preguntarla.
                if (!addsDetails(medicine, current) && !current.needsFirstDose())
                    unchanged.add(current.id());
                return completedWith(medicine, current)
                        .withId(current.id())
                        .withStartDate(current.startDate())
                        .withSchedule(current.firstDose(), current.hours());
            });

        List<MedicineChange> changes = new ArrayList<>();
        for (Function<Medicine, String> name : List.<Function<Medicine, String>>of(
                MedicineMatcher::fullName, MedicineMatcher::baseName)) {
            takeChanges(result, unmatched, fromReplaced, name);
            changes.addAll(takeChanges(result, unmatched, fromOthers, name));
        }
        return new MedicineComparison(result, changes, unchanged);
    }

    /// Una foto puede traer el original y la copia. Si la vía o las indicaciones son distintas no se unen:
    /// pueden ser las gotas de cada ojo.
    public List<Medicine> mergeIdentical(List<Medicine> medicines) {
        List<Medicine> result = new ArrayList<>();
        for (Medicine medicine : medicines) {
            int repeated = IntStream.range(0, result.size())
                    .filter(index -> isCopy(result.get(index), medicine))
                    .findFirst().orElse(-1);
            if (repeated < 0)
                result.add(medicine);
            else
                result.set(repeated, merge(result.get(repeated), medicine));
        }
        return List.copyOf(result);
    }

    /// Agrupa por nombre para que nunca se sumen la dosis anterior y la nueva.
    private List<MedicineChange> takeChanges(List<Medicine> result, Set<String> unmatched,
            List<Medicine> available, Function<Medicine, String> name) {
        Map<String, List<Medicine>> currentByName = available.stream()
                .collect(Collectors.groupingBy(name, LinkedHashMap::new, Collectors.toList()));

        List<MedicineChange> changes = new ArrayList<>();
        currentByName.forEach((sharedName, current) -> {
            List<Medicine> updated = new ArrayList<>();
            result.replaceAll(medicine -> {
                if (!unmatched.contains(medicine.id()) || !name.apply(medicine).equals(sharedName))
                    return medicine;
                unmatched.remove(medicine.id());
                // Un id no se repite: si la receta nueva trae más, las que sobran conservan el suyo.
                Medicine carried = updated.size() < current.size()
                        ? replacing(current.get(updated.size()), medicine)
                        : medicine;
                updated.add(carried);
                return carried;
            });
            if (!updated.isEmpty()) {
                available.removeAll(current);
                changes.add(new MedicineChange(current, updated));
            }
        });
        return changes;
    }

    /// Si el tratamiento es el mismo, el plazo no vuelve a empezar. Con la misma frecuencia sigue el mismo horario,
    /// aunque cambie la cantidad.
    private Medicine replacing(Medicine current, Medicine medicine) {
        Medicine carried = medicine.withId(current.id());
        if (sameFrequency(current, medicine))
            carried = carried.withSchedule(current.firstDose(), current.hours());
        return sameTreatment(current, medicine) ? carried.withStartDate(current.startDate()) : carried;
    }

    private Optional<Medicine> takeIdentical(List<Medicine> available, Medicine medicine,
            BiPredicate<Medicine, Medicine> sameDetails) {
        Optional<Medicine> found = available.stream()
                .filter(current -> sameTreatment(current, medicine) && sameDetails.test(current, medicine))
                .findFirst();
        found.ifPresent(available::remove);
        return found;
    }

    private boolean isCopy(Medicine one, Medicine other) {
        return sameTreatment(one, other) && compatibleDetails(one, other);
    }

    private static Medicine merge(Medicine one, Medicine other) {
        return one.hasUnreadableDetails() ? completedWith(other, one) : completedWith(one, other);
    }

    private static boolean equalDetails(Medicine one, Medicine other) {
        return compatibleDetails(one, other) && !addsDetails(one, other) && !addsDetails(other, one);
    }

    private static boolean compatibleDetails(Medicine one, Medicine other) {
        return compatibleRoute(one, other) && compatibleInstructions(one, other);
    }

    /// "VO" y "oral" son la misma vía. Si falta en una de las dos, no las distingue.
    static boolean compatibleRoute(Medicine one, Medicine other) {
        return isBlank(one.route()) || isBlank(other.route())
                || routePhrase(one.route()).equals(routePhrase(other.route()));
    }

    /// Si faltan en una de las dos, no las distinguen: la copia pudo salir borrosa.
    static boolean compatibleInstructions(Medicine one, Medicine other) {
        return isBlank(one.instructions()) || isBlank(other.instructions())
                || words(one.instructions()).equals(words(other.instructions()));
    }

    /// `one` trae una vía o unas indicaciones que a `other` le faltan.
    private static boolean addsDetails(Medicine one, Medicine other) {
        return isBlank(other.route()) && !isBlank(one.route())
                || isBlank(other.instructions()) && !isBlank(one.instructions());
    }

    private static Medicine completedWith(Medicine medicine, Medicine other) {
        return medicine.withDetails(
                isBlank(medicine.route()) ? other.route() : medicine.route(),
                isBlank(medicine.instructions()) ? other.instructions() : medicine.instructions());
    }

    /// "Cada 8 horas" y "3 veces al día" son iguales, sin importar a qué hora fue la primera toma. Sin intervalo ni
    /// comidas, decide lo que dice la receta.
    static boolean sameFrequency(Medicine one, Medicine other) {
        if (one.clockInterval().isPresent() || other.clockInterval().isPresent())
            return one.clockInterval().equals(other.clockInterval());
        if (one.followsMeals() && other.followsMeals())
            return one.mealMoments().equals(other.mealMoments());
        return one.followsMeals() == other.followsMeals()
                && one.asNeeded() == other.asNeeded()
                && Objects.equals(one.waitingTimeHours(), other.waitingTimeHours())
                && Objects.equals(one.timesPerDay(), other.timesPerDay())
                && one.mealMoments().equals(other.mealMoments())
                && words(one.originalText()).equals(words(other.originalText()));
    }

    private static String dose(Medicine medicine) {
        return isBlank(medicine.dose()) ? "" : words(everydayDose(medicine.dose()));
    }

    private static String fullName(Medicine medicine) {
        return words(medicine.name());
    }

    private static String baseName(Medicine medicine) {
        String name = words(CONCENTRATION.matcher(normalize(medicine.name())).replaceAll(" "));
        return name.isEmpty() ? fullName(medicine) : name;
    }

    /// Una foto puede decir "50mg" y otra "50 mg". Los decimales se conservan separados para no confundir
    /// 12.5 con 125.
    private static String words(String text) {
        return isBlank(text) ? "" : normalize(text)
                .replaceAll("[^\\p{L}\\p{N}%]+", " ")
                .replaceAll("(?<=\\p{N}) (?=[\\p{L}%])", "")
                .strip();
    }
}
