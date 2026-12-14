package com.mediai.senior.domain.services;

import static com.mediai.senior.domain.services.MedicineWording.everydayDose;
import static com.mediai.senior.domain.services.MedicineWording.isOral;
import static com.mediai.senior.domain.services.MedicineWording.routePhrase;
import static com.mediai.senior.domain.services.MedicineWording.verb;
import static com.mediai.senior.domain.services.ShortPhrases.isBlank;
import static com.mediai.senior.domain.services.ShortPhrases.join;
import static com.mediai.senior.domain.services.ShortPhrases.phrases;
import static com.mediai.senior.domain.services.TimeWording.article;
import static com.mediai.senior.domain.services.TimeWording.date;
import static com.mediai.senior.domain.services.TimeWording.dayOf;
import static com.mediai.senior.domain.services.TimeWording.momentOf;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.valueobjects.MedicineChange;
import com.mediai.senior.domain.valueobjects.ProcessStep;
import com.mediai.senior.domain.valueobjects.ReadingResult.IllegibleReason;
import com.mediai.senior.domain.valueobjects.ScheduledDose;

/// Decide qué se le dice al usuario y en qué orden.
public final class PhraseBuilder {

    private static final int MOMENTS_PER_PHRASE = 3;
    private static final String ASK_PHARMACIST = "Pregunte a su farmacéutico.";

    /// "Encontré 3 medicinas: Losartán, Metformina y Omeprazol."
    public List<String> found(List<Medicine> medicines) {
        String amount = medicines.size() == 1 ? "una medicina" : medicines.size() + " medicinas";
        String names = join(medicines.stream().map(Medicine::name).toList());
        return phrases(Stream.of("Encontré " + amount + ": " + names));
    }

    public List<String> retakePhoto(IllegibleReason reason) {
        String cause = switch (reason) {
            case DARK -> "La foto salió oscura";
            case BLURRY -> "La foto salió borrosa";
            case INCOMPLETE -> "La receta no se ve completa";
            case UNCLEAR -> "No pude leer bien la receta";
        };
        return phrases(Stream.of(cause, "Por favor, tome la foto otra vez"));
    }

    public List<String> askForHelp() {
        return phrases(Stream.of("Pida ayuda a su farmacéutico o a un familiar"));
    }

    public List<String> prescriptionSaved() {
        return phrases(Stream.of("Listo, su receta quedó guardada"));
    }

    public List<String> alreadySaved() {
        return phrases(Stream.of("Esta receta ya está guardada"));
    }

    /// Termina con una sola pregunta, que se responde con "Sí" o "No".
    public List<String> askChange(List<MedicineChange> changes) {
        boolean onlyDoses = changes.stream().map(ChangeWording::of).allMatch(ChangeWording::onlyDose);
        boolean one = changes.size() == 1;
        String question = onlyDoses
                ? "¿Su médico le cambió " + (one ? "la dosis?" : "estas dosis?")
                : "¿Su médico le hizo " + (one ? "este cambio?" : "estos cambios?");
        return phrases(Stream.concat(
                changes.stream().map(ChangeWording::of)
                        .flatMap(wording -> Stream.concat(wording.before().stream(), wording.after().stream())),
                Stream.of(question)));
    }

    /// Una sola pregunta por receta: las demás tomas se cuentan desde esa hora.
    public List<String> askFirstDose(List<Medicine> medicines) {
        boolean swallowed = medicines.stream().anyMatch(medicine -> verb(medicine).equals("Tome"));
        String names = join(medicines.stream().map(Medicine::name).distinct().toList());
        return phrases(Stream.of("¿Cuándo " + (swallowed ? "toma" : "usa") + " la primera dosis de " + names + "?"));
    }

    /// @param othersSaved la receta nueva traía otras medicinas y esas sí se guardaron
    public List<String> keptCurrent(List<MedicineChange> changes, boolean othersSaved) {
        List<String> names = changes.stream()
                .flatMap(change -> change.current().stream()).map(Medicine::name).distinct().toList();
        return phrases(Stream.of(
                join(names) + (names.size() == 1 ? " sigue" : " siguen") + " igual que antes",
                othersSaved ? "Guardé lo demás de la receta nueva" : "No guardé la receta nueva",
                ASK_PHARMACIST));
    }

    /// La numeración es una sola para todas las recetas.
    public List<ProcessStep> steps(List<Prescription> prescriptions, LocalDate today) {
        int total = prescriptions.stream().mapToInt(prescription -> prescription.medicinesOn(today).size()).sum();
        List<ProcessStep> steps = new ArrayList<>();
        for (Prescription prescription : prescriptions)
            for (Medicine medicine : prescription.medicinesOn(today))
                steps.add(new ProcessStep(steps.size() + 1, total, prescription.id(), medicine.id(),
                        medicine.name(), medicine.dose(), medicine.originalText(), describe(medicine), medicine.form(),
                        medicine.hours(), medicine.followsMeals() ? medicine.mealMoments() : List.of(),
                        medicine.lastDose().orElse(null)));
        return List.copyOf(steps);
    }

    public List<String> dueNow(List<ScheduledDose> doses) {
        return phrases(doses.stream().flatMap(dose -> {
            Medicine medicine = dose.medicine();
            if (isBlank(medicine.dose()))
                return Stream.of("Ahora le toca " + medicine.name() + ", " + momentOf(dose),
                        "No encontré la cantidad", ASK_PHARMACIST);
            return Stream.of("Ahora " + verb(medicine).toLowerCase(Locale.ROOT) + " " + everydayDose(medicine.dose())
                    + " de " + medicine.name() + ", " + momentOf(dose));
        }));
    }

    /// @param upcoming tomas pendientes, de la más cercana a la más lejana
    public List<String> nothingNow(List<ScheduledDose> upcoming, LocalDateTime now) {
        Stream<String> next = upcoming.stream()
                .filter(dose -> dose.dateTime().equals(upcoming.getFirst().dateTime()))
                .map(dose -> "Después le toca " + dose.medicine().name() + ", " + dayOf(dose, now) + momentOf(dose));
        return phrases(Stream.concat(Stream.of("Ahora no le toca ninguna medicina con hora fija"), next));
    }

    /// Evita que "no le toca ninguna medicina" oculte las que no tienen hora fija.
    public List<String> withoutFixedMoments(List<Medicine> medicines) {
        return phrases(medicines.stream()
                .filter(medicine -> !medicine.hasFixedMoments())
                .flatMap(medicine -> Stream.concat(
                        Stream.of(medicine.name() + " no tiene hora fija"),
                        isBlank(medicine.originalText())
                                ? Stream.of(ASK_PHARMACIST)
                                : Stream.of("La receta dice: " + medicine.originalText()))));
    }

    private List<String> describe(Medicine medicine) {
        List<String> sentences = new ArrayList<>();
        List<String> missing = new ArrayList<>();

        if (isBlank(medicine.dose())) {
            sentences.add("Esta medicina es " + medicine.name());
            missing.add("la cantidad");
        } else {
            sentences.add(verb(medicine) + " " + everydayDose(medicine.dose()) + " de " + medicine.name());
        }

        if (!isBlank(medicine.route()) && !isOral(medicine.route()))
            sentences.add(routePhrase(medicine.route()));

        if (medicine.followsMeals())
            sentences.addAll(momentSentences(medicine.mealMoments(), MealMoment::phrase, ""));
        else if (!medicine.hours().isEmpty())
            sentences.addAll(momentSentences(medicine.hours(), TimeWording::hour,
                    article(medicine.hours().getFirst())));
        else if (!isBlank(medicine.originalText()))
            sentences.add("La receta dice: " + medicine.originalText());
        else
            missing.add("el horario");

        if (!isBlank(medicine.instructions()))
            sentences.add("Indicación: " + medicine.instructions());

        medicine.lastDay().ifPresentOrElse(
                lastDay -> sentences.add("Hasta el " + date(lastDay)),
                () -> missing.add("la fecha final"));

        if (!missing.isEmpty())
            sentences.add("No encontré " + join(missing));
        if (medicine.hasUnreadableDetails())
            sentences.add("Hay un detalle que no pude leer bien");
        if (!missing.isEmpty() || medicine.hasUnreadableDetails())
            sentences.add(ASK_PHARMACIST);

        return phrases(sentences.stream());
    }

    /// "A las 6 de la mañana, 2 de la tarde y 10 de la noche".
    private static <T> List<String> momentSentences(List<T> moments, Function<T, String> toPhrase, String article) {
        return IntStream.iterate(0, start -> start < moments.size(), start -> start + MOMENTS_PER_PHRASE)
                .mapToObj(start -> {
                    List<T> group = moments.subList(start, Math.min(start + MOMENTS_PER_PHRASE, moments.size()));
                    return (start == 0 ? "" : "También ") + article + join(group.stream().map(toPhrase).toList());
                })
                .toList();
    }
}
