package com.mediai.senior.domain.valueobjects;

import java.time.LocalTime;

public record DoseAdministration(String medicineName, String dose, LocalTime hourAdministered) {

}
