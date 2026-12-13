package com.mediai.senior.domain.models;

import com.mediai.senior.domain.enums.StatusEnum;

public record Medicine(
        String name,
        String dose,
        Integer waitingTimeHours,
        Integer timesPerDay,
        Integer durationDays,
        String instructions,
        StatusEnum status,
        String originalText

) {

    public Integer intervalBetweenDoses() {
        if (waitingTimeHours != null && waitingTimeHours > 0)
            return waitingTimeHours;
        if (timesPerDay != null && timesPerDay > 0)
            return 24 / timesPerDay;
        return 0;
    }
}
