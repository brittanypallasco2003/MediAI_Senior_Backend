package com.mediai.senior.domain.models;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import com.mediai.senior.domain.enums.StatusEnum;

public record Prescription
(
    String id,
    String userId,
    StatusEnum status,
    LocalDateTime createdAt,
    LocalDateTime startDate,
    LocalTime startHour,
    Set<Medicine> medicines
)
{

}
