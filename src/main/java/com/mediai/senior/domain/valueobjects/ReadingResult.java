package com.mediai.senior.domain.valueobjects;

import java.util.List;
import java.util.stream.Stream;

import com.mediai.senior.domain.enums.Confidence;
import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.models.Medicine;

/// Lo que se leyó de la foto. Si el nombre, la dosis o la frecuencia de una medicina es dudoso, se descarta
/// la lectura completa.
///
/// @param reason null si la lectura es legible
public record ReadingResult(List<MedicineReading> medicines, IllegibleReason reason) {

    public ReadingResult {
        medicines = medicines == null ? List.of() : List.copyOf(medicines);
        if (reason == null && (medicines.isEmpty() || !medicines.stream().allMatch(MedicineReading::isReliable)))
            reason = IllegibleReason.UNCLEAR;
        if (reason != null)
            medicines = List.of();
    }

    public static ReadingResult illegible(IllegibleReason reason) {
        return new ReadingResult(List.of(), reason);
    }

    public boolean isLegible() {
        return reason == null;
    }

    public enum IllegibleReason {
        DARK,
        BLURRY,
        INCOMPLETE,
        UNCLEAR,
    }

    /// Sin confianza indicada, el dato se trata como dudoso.
    public record Field<T>(T value, Confidence confidence) {

        public Field {
            if (confidence == null)
                confidence = Confidence.LOW;
            if (confidence == Confidence.HIGH && (value == null || value instanceof String text && text.isBlank()))
                confidence = Confidence.ABSENT;
            if (confidence == Confidence.ABSENT)
                value = null;
        }

        public static <T> Field<T> absent() {
            return new Field<>(null, Confidence.ABSENT);
        }

        /// Es null si el dato es dudoso o no está escrito.
        public T reliableValue() {
            return confidence == Confidence.HIGH ? value : null;
        }

        boolean isLow() {
            return confidence == Confidence.LOW;
        }
    }

    /// @param text frecuencia tal como está escrita
    public record Frequency(
            String text,
            Integer waitingTimeHours,
            Integer timesPerDay,
            List<MealMoment> mealMoments,
            boolean asNeeded) {

    }

    public record MedicineReading(
            Field<String> name,
            Field<String> dose,
            Field<String> route,
            Field<MedicineForm> form,
            Field<Frequency> frequency,
            Field<Integer> durationDays,
            Field<String> instructions) {

        public MedicineReading {
            name = orLow(name);
            dose = orLow(dose);
            route = orLow(route);
            form = orLow(form);
            frequency = orLow(frequency);
            durationDays = orLow(durationDays);
            instructions = orLow(instructions);
        }

        /// El nombre es obligatorio. La dosis y la frecuencia pueden faltar, pero no ser dudosas.
        boolean isReliable() {
            return name.confidence() == Confidence.HIGH && !dose.isLow() && !frequency.isLow();
        }

        /// Las horas quedan vacías: las asigna `DoseScheduleCalculator` cuando el usuario dice su primera toma.
        public Medicine toMedicine(String id) {
            Frequency read = frequency.reliableValue();
            boolean unreadableDetails = Stream.of(route, durationDays, instructions).anyMatch(Field::isLow);
            return new Medicine(
                    id,
                    name.reliableValue(),
                    dose.reliableValue(),
                    route.reliableValue(),
                    form.reliableValue(),
                    read == null ? null : read.waitingTimeHours(),
                    read == null ? null : read.timesPerDay(),
                    read != null && read.asNeeded(),
                    read == null ? List.of() : read.mealMoments(),
                    List.of(),
                    durationDays.reliableValue(),
                    null,
                    null,
                    instructions.reliableValue(),
                    StatusEnum.PENDING,
                    read == null ? null : read.text(),
                    unreadableDetails);
        }

        private static <T> Field<T> orLow(Field<T> field) {
            return field == null ? new Field<>(null, Confidence.LOW) : field;
        }
    }
}
