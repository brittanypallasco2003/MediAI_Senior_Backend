package com.mediai.senior.domain.valueobjects;

import java.util.List;
import java.util.Set;

import com.mediai.senior.domain.models.Medicine;

/// La receta nueva comparada con lo que ya se toma.
///
/// @param medicines    todas las de la receta nueva, en su orden
/// @param changes      cambios que el usuario debe confirmar
/// @param unchangedIds medicinas a las que la receta nueva no les agrega nada
public record MedicineComparison(List<Medicine> medicines, List<MedicineChange> changes, Set<String> unchangedIds) {

    public MedicineComparison {
        medicines = List.copyOf(medicines);
        changes = List.copyOf(changes);
        unchangedIds = Set.copyOf(unchangedIds);
    }

    /// Las que no dependen de la respuesta del usuario.
    public List<Medicine> medicinesWithoutChanges() {
        return medicines.stream()
                .filter(medicine -> changes.stream().noneMatch(change -> change.updated().contains(medicine)))
                .toList();
    }
}
