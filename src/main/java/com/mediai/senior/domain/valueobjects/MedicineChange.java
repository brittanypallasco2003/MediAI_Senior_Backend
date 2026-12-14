package com.mediai.senior.domain.valueobjects;

import java.util.List;

import com.mediai.senior.domain.models.Medicine;

/// Medicina que ya se toma y que la receta nueva trae distinta. Puede haber varias por lado: una pastilla
/// de mañana y dos de noche pueden pasar a ser una sola indicación.
///
/// @param current las que se están tomando
/// @param updated las que trae la receta nueva en su lugar
public record MedicineChange(List<Medicine> current, List<Medicine> updated) {

    public MedicineChange {
        current = List.copyOf(current);
        updated = List.copyOf(updated);
    }
}
