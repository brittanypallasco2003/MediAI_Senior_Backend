package com.mediai.senior.domain;

import java.time.LocalDateTime;
import java.util.List;

import com.mediai.senior.domain.enums.MealMoment;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.enums.StatusEnum;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.services.DoseScheduleCalculator;

public final class Fixtures {

    /** Lunes. */
    public static final LocalDateTime MONDAY = LocalDateTime.of(2026, 12, 14, 8, 0);

    private static final DoseScheduleCalculator CALCULATOR = new DoseScheduleCalculator();

    private Fixtures() {
    }

    public static Medicine every(int hours, Integer durationDays) {
        return medicine("Losartán", hours, null, false, List.of(), durationDays, "cada " + hours + " horas");
    }

    public static Medicine timesPerDay(int times) {
        return medicine("Losartán", null, times, false, List.of(), 5, times + " veces al día");
    }

    public static Medicine withMeals(Integer timesPerDay, MealMoment... moments) {
        return medicine("Metformina", null, timesPerDay, false, List.of(moments), 5, "con comidas");
    }

    public static Medicine medicine(String name, Integer waitingTimeHours, Integer timesPerDay, boolean asNeeded,
            List<MealMoment> moments, Integer durationDays, String originalText) {
        return CALCULATOR.schedule(new Medicine("id-" + name, name, "1 tab", "VO", MedicineForm.PILL,
                waitingTimeHours, timesPerDay, asNeeded, moments, List.of(), durationDays, null, null,
                StatusEnum.PENDING, originalText, false), DoseScheduleCalculator.FIRST_HOUR);
    }

    public static Medicine detailed(String dose, String route, MedicineForm form, String instructions,
            boolean unreadableDetails) {
        return CALCULATOR.schedule(new Medicine("id", "Timolol", dose, route, form, 12, null, false, List.of(),
                List.of(), 5, null, instructions, StatusEnum.PENDING, "cada 12 horas", unreadableDetails),
                DoseScheduleCalculator.FIRST_HOUR);
    }

    public static Prescription pending(Medicine... medicines) {
        return new Prescription("rx-1", "user-1", StatusEnum.PENDING, MONDAY, null,
                DoseScheduleCalculator.FIRST_HOUR, null, List.of(medicines));
    }

    /** Confirmada el lunes 14 de diciembre de 2026 a las 8:00. */
    public static Prescription active(Medicine... medicines) {
        return activeSince(MONDAY, medicines);
    }

    public static Prescription activeSince(LocalDateTime confirmedAt, Medicine... medicines) {
        return pending(medicines).confirm(confirmedAt, List.of(medicines));
    }
}
