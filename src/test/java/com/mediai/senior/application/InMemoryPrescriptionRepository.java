package com.mediai.senior.application;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.repository.PrescriptionRepository;

public final class InMemoryPrescriptionRepository implements PrescriptionRepository {

    private final Map<String, Prescription> byId = new LinkedHashMap<>();
    private int writes;

    @Override
    public Optional<Prescription> findById(String userId, String prescriptionId) {
        return Optional.ofNullable(byId.get(prescriptionId))
                .filter(prescription -> prescription.userId().equals(userId));
    }

    @Override
    public List<Prescription> findActive(String userId) {
        return byId.values().stream()
                .filter(prescription -> prescription.userId().equals(userId))
                .filter(prescription -> prescription.status() == StatusEnum.ACTIVE)
                .sorted(Comparator.comparing(Prescription::startDate))
                .toList();
    }

    @Override
    public Prescription saveReading(Prescription reading) {
        Prescription saved = byId.get(reading.id());
        if (saved != null && !saved.isExpiredReadingAt(reading.createdAt()))
            return saved;
        saveAll(List.of(reading));
        return reading;
    }

    @Override
    public void saveAll(List<Prescription> prescriptions) {
        writes++;
        prescriptions.forEach(prescription -> byId.put(prescription.id(), prescription));
    }

    /** Veces que se guardó, para comprobar que todo se escribe junto o que no se escribió nada. */
    public int writes() {
        return writes;
    }
}
