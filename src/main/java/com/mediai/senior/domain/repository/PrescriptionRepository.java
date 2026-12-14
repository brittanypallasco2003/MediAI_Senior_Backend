package com.mediai.senior.domain.repository;

import java.util.List;
import java.util.Optional;

import com.mediai.senior.domain.models.Prescription;

/// Toda búsqueda pide el usuario: una receta ajena responde igual que una inexistente.
public interface PrescriptionRepository {

    Optional<Prescription> findById(String userId, String prescriptionId);

    /// De la más antigua a la más reciente. Puede incluir tratamientos ya terminados.
    List<Prescription> findActive(String userId);

    /// Si la foto ya tiene una lectura vigente, conserva esa: el usuario oye y confirma siempre la misma.
    ///
    /// @return la lectura o receta que quedó guardada
    Prescription saveReading(Prescription reading);

    /// Guarda todas o ninguna.
    void saveAll(List<Prescription> prescriptions);
}
