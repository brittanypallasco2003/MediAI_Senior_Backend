package com.mediai.senior.infrastructure.adapters.output.bedrock;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mediai.senior.domain.enums.Confidence;
import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.infrastructure.adapters.output.bedrock.PrescriptionTranscript.PhotoQuality;

import software.amazon.awssdk.core.document.Document;

/** El esquema JSON de PrescriptionTranscript. Todo es obligatorio: un dato ausente se declara, no se omite. */
final class TranscriptSchema {

    private TranscriptSchema() {
    }

    static Document build() {
        return object(null, Map.entry("imageQuality",
                options("Estado de la foto. Si no es LEGIBLE, medicines va vacía", PhotoQuality.values())),
                Map.entry("cutAtTheEdge", type("boolean",
                        "true si el borde de la foto corta alguna palabra o línea")),
                Map.entry("medicines",
                        array("Un elemento por cada medicina de la receta, en el orden en que aparece", medicine())));
    }

    private static Document medicine() {
        return object(null,
                Map.entry("lines", type("string",
                        "Copia literal y completa de todas las líneas de esta medicina, letra por letra")),
                Map.entry("name", text("Nombre con su concentración, por ejemplo: Losartán 50 mg")),
                Map.entry("dose", text("Solo la cantidad de cada toma, sin la frecuencia ni la duración, por ejemplo: 1 tableta")),
                Map.entry("route", text("Vía de administración, por ejemplo: oral. Un horario como en ayunas no es una vía")),
                Map.entry("form", object("Presentación de la medicina",
                        Map.entry("value", options(null, MedicineForm.values())),
                        confidence())),
                Map.entry("frequency", object("Cada cuánto se toma",
                        Map.entry("text", type("string",
                                "Frecuencia tal como está escrita, por ejemplo: cada 8 horas")),
                        Map.entry("everyHours", type("integer", "Horas entre tomas, solo si están escritas. Si no, 0")),
                        Map.entry("timesPerDay", type("integer", "Tomas al día, solo si están escritas. Si no, 0")),
                        Map.entry("mealMoments", array("Comidas o momentos del día escritos. Vacía si no hay",
                                options(null, MealMoment.values()))),
                        Map.entry("asNeeded", type("boolean",
                                "true si solo se toma cuando hay un síntoma, como dolor o fiebre")),
                        confidence())),
                Map.entry("duration", object("Duración del tratamiento",
                        Map.entry("text", type("string",
                                "Duración tal como está escrita, por ejemplo: 1 semana. Vacía si no está escrita")),
                        confidence())),
                Map.entry("instructions", text("Otras indicaciones escritas para esta medicina")));
    }

    private static Document text(String description) {
        return object(description, Map.entry("value", type("string", null)), confidence());
    }

    private static Map.Entry<String, Document> confidence() {
        return Map.entry("valueConfidence", options("Qué tan seguro es el dato anterior", Confidence.values()));
    }

    @SafeVarargs
    private static Document object(String description, Map.Entry<String, Document>... properties) {
        Map<String, Document> byName = new LinkedHashMap<>();
        for (Map.Entry<String, Document> property : properties)
            byName.put(property.getKey(), property.getValue());

        Map<String, Document> schema = described("object", description);
        schema.put("properties", Document.fromMap(byName));
        schema.put("required", strings(List.copyOf(byName.keySet())));
        return Document.fromMap(schema);
    }

    private static Document array(String description, Document items) {
        Map<String, Document> schema = described("array", description);
        schema.put("items", items);
        return Document.fromMap(schema);
    }

    private static Document options(String description, Enum<?>[] values) {
        Map<String, Document> schema = described("string", description);
        schema.put("enum", strings(Arrays.stream(values).map(Enum::name).toList()));
        return Document.fromMap(schema);
    }

    private static Document type(String type, String description) {
        return Document.fromMap(described(type, description));
    }

    private static Map<String, Document> described(String type, String description) {
        Map<String, Document> schema = new LinkedHashMap<>();
        schema.put("type", Document.fromString(type));
        if (description != null)
            schema.put("description", Document.fromString(description));
        return schema;
    }

    private static Document strings(List<String> values) {
        return Document.fromList(values.stream().map(Document::fromString).toList());
    }
}
