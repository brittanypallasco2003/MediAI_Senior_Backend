package com.mediai.senior.domain.repository;

import java.time.LocalDateTime;
import java.util.List;

import com.mediai.senior.domain.valueobjects.DoseAdministration;

public interface DoseRepository {

    /// La medicina, la fecha y la hora programada identifican la toma: guardarla otra vez no la duplica.
    void save(String userId, DoseAdministration dose);

    /// Busca por hora programada, con ambos límites incluidos.
    List<DoseAdministration> findBetween(String userId, LocalDateTime from, LocalDateTime to);
}
