package com.mediai.senior.infrastructure.adapters.output.bedrock;

import java.util.List;

import com.mediai.senior.domain.enums.Confidence;
import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.valueobjects.ReadingResult;
import com.mediai.senior.domain.valueobjects.ReadingResult.Field;
import com.mediai.senior.domain.valueobjects.ReadingResult.Frequency;
import com.mediai.senior.domain.valueobjects.ReadingResult.IllegibleReason;
import com.mediai.senior.domain.valueobjects.ReadingResult.MedicineReading;

/**
 * Lo que el modelo debe responder, según TranscriptSchema.
 * Un dato ausente llega como texto vacío o 0, y aquí se convierte en null.
 */
record PrescriptionTranscript(PhotoQuality imageQuality, boolean cutAtTheEdge, List<Item> medicines) {

    enum PhotoQuality {
        LEGIBLE,
        DARK,
        BLURRY,
        INCOMPLETE,
        UNCLEAR,
    }

    record Text(String value, Confidence valueConfidence) {

        Field<String> toField() {
            return new Field<>(value == null ? null : value.strip(), valueConfidence);
        }

        /**
         * Un dato "seguro" que no está en las líneas copiadas lo completó el modelo: cuenta como no
         * escrito. Uno dudoso sigue siendo dudoso.
         */
        Field<String> toFieldIfWrittenIn(String lines) {
            boolean invented = valueConfidence == Confidence.HIGH && !new WrittenText(lines).contains(value);
            return invented ? Field.absent() : toField();
        }
    }

    record Form(MedicineForm value, Confidence valueConfidence) {
    }

    record Duration(String text, Confidence valueConfidence) {

        /** Escrita pero sin poder convertirla es un dato dudoso, no uno ausente. */
        Field<Integer> toField() {
            WrittenText written = new WrittenText(text);
            if (written.isEmpty() || written.isOpenEnded() || valueConfidence == Confidence.ABSENT)
                return Field.absent();
            Integer days = written.days();
            return new Field<>(days, days == null ? Confidence.LOW : valueConfidence);
        }
    }

    record Timing(
            String text,
            int everyHours,
            int timesPerDay,
            List<MealMoment> mealMoments,
            boolean asNeeded,
            Confidence valueConfidence) {
    }

    /** @param lines todas las líneas de la medicina, para comprobar lo demás */
    record Item(
            String lines,
            Text name,
            Text dose,
            Text route,
            Form form,
            Timing frequency,
            Duration duration,
            Text instructions) {

        MedicineReading toReading() {
            return new MedicineReading(
                    field(name),
                    fieldIfWritten(dose),
                    fieldIfWritten(route),
                    form == null ? null : new Field<>(form.value(), form.valueConfidence()),
                    frequency == null ? null : frequencyField(),
                    duration == null ? null : duration.toField(),
                    field(instructions));
        }

        private Field<Frequency> frequencyField() {
            return new Field<>(toFrequency(), matchesTheLines() ? frequency.valueConfidence() : Confidence.LOW);
        }

        /** Si el modelo se contradice, no se sabe cuál de los dos datos es el correcto. */
        private boolean matchesTheLines() {
            WrittenText written = new WrittenText(lines);
            return !written.isEmpty()
                    && agrees(written.everyHours(), frequency.everyHours())
                    && agrees(written.timesPerDay(), frequency.timesPerDay())
                    && written.mentionsTheSameMeals(moments());
        }

        private static boolean agrees(Integer written, int read) {
            return written == null || written == read;
        }

        private List<MealMoment> moments() {
            return frequency.mealMoments() == null ? List.of() : frequency.mealMoments();
        }

        private Frequency toFrequency() {
            return new Frequency(
                    textWithCondition(),
                    positiveOrNull(frequency.everyHours()),
                    positiveOrNull(frequency.timesPerDay()),
                    moments(),
                    frequency.asNeeded() || new WrittenText(lines).isAsNeeded());
        }

        /**
         * El modelo a veces deja en la frecuencia solo "cada 6 horas" de "cada 6 horas si hay dolor".
         * Sin la condición, la persona tomaría la medicina sin necesitarla.
         */
        private String textWithCondition() {
            String text = frequency.text() == null ? "" : frequency.text().strip();
            String condition = new WrittenText(lines).condition();
            return condition == null || new WrittenText(text).isAsNeeded()
                    ? text
                    : (text + " " + condition).strip();
        }

        private Field<String> fieldIfWritten(Text text) {
            return text == null ? null : text.toFieldIfWrittenIn(lines);
        }

        private static Field<String> field(Text text) {
            return text == null ? null : text.toField();
        }

        private static Integer positiveOrNull(int value) {
            return value > 0 ? value : null;
        }
    }

    /** ReadingResult descarta toda la lectura si un dato esencial no es confiable. */
    ReadingResult toResult() {
        IllegibleReason reason = switch (imageQuality) {
            case LEGIBLE -> cutAtTheEdge ? IllegibleReason.INCOMPLETE : null;
            case DARK -> IllegibleReason.DARK;
            case BLURRY -> IllegibleReason.BLURRY;
            case INCOMPLETE -> IllegibleReason.INCOMPLETE;
            case UNCLEAR -> IllegibleReason.UNCLEAR;
            case null -> IllegibleReason.UNCLEAR;
        };
        return reason == null
                ? new ReadingResult(medicines == null ? List.of() : medicines.stream().map(Item::toReading).toList(), null)
                : ReadingResult.illegible(reason);
    }
}
