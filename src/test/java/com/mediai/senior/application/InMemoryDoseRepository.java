package com.mediai.senior.application;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.mediai.senior.domain.repository.DoseRepository;
import com.mediai.senior.domain.valueobjects.DoseAdministration;

public final class InMemoryDoseRepository implements DoseRepository {

    private record Saved(String userId, DoseAdministration dose) {

        LocalDateTime scheduledAt() {
            return dose.date().atTime(dose.scheduledHour());
        }
    }

    private final List<Saved> saved = new ArrayList<>();

    @Override
    public void save(String userId, DoseAdministration dose) {
        saved.add(new Saved(userId, dose));
    }

    @Override
    public List<DoseAdministration> findBetween(String userId, LocalDateTime from, LocalDateTime to) {
        return saved.stream()
                .filter(entry -> entry.userId().equals(userId))
                .filter(entry -> !entry.scheduledAt().isBefore(from) && !entry.scheduledAt().isAfter(to))
                .map(Saved::dose)
                .toList();
    }

    public List<DoseAdministration> all() {
        return saved.stream().map(Saved::dose).toList();
    }
}
