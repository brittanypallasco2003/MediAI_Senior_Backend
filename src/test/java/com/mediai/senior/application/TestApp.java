package com.mediai.senior.application;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import com.mediai.senior.application.ports.input.ConfirmPrescriptionUseCase;
import com.mediai.senior.application.ports.input.ConfirmPrescriptionUseCase.ChangeAnswer;
import com.mediai.senior.application.ports.input.FindDosesUseCase;
import com.mediai.senior.application.ports.input.FindPrescriptionUseCase;
import com.mediai.senior.application.ports.input.GetCurrentDoseUseCase;
import com.mediai.senior.application.ports.input.ReadPrescriptionUseCase;
import com.mediai.senior.application.ports.input.RegisterDoseUseCase;
import com.mediai.senior.application.results.PrescriptionConfirmation;
import com.mediai.senior.application.results.PrescriptionReading;
import com.mediai.senior.application.services.ConfirmPrescriptionService;
import com.mediai.senior.application.services.FindDosesService;
import com.mediai.senior.application.services.FindPrescriptionService;
import com.mediai.senior.application.services.GetCurrentDoseService;
import com.mediai.senior.application.services.ReadPrescriptionService;
import com.mediai.senior.application.services.RegisterDoseService;
import com.mediai.senior.application.services.RequestPhotoUploadService;
import com.mediai.senior.application.services.VoiceService;
import com.mediai.senior.domain.enums.Confidence;
import com.mediai.senior.domain.enums.MedicineForm;
import com.mediai.senior.domain.models.Medicine;
import com.mediai.senior.domain.models.Prescription;
import com.mediai.senior.domain.services.DoseScheduleCalculator;
import com.mediai.senior.domain.services.MedicineMatcher;
import com.mediai.senior.domain.services.PhraseBuilder;
import com.mediai.senior.domain.valueobjects.ReadingResult;
import com.mediai.senior.domain.valueobjects.ReadingResult.Field;
import com.mediai.senior.domain.valueobjects.ReadingResult.Frequency;
import com.mediai.senior.domain.valueobjects.ReadingResult.MedicineReading;
import com.mediai.senior.infrastructure.config.UseCases;

/** Arma los servicios con adaptadores en memoria, como lo hará Dependencies con los de AWS. */
public final class TestApp {

    public static final String USER = "user-1";
    public static final String OTHER_USER = "user-2";

    public final InMemoryPrescriptionRepository prescriptions = new InMemoryPrescriptionRepository();
    public final InMemoryDoseRepository doses = new InMemoryDoseRepository();
    public final InMemoryStorage storage = new InMemoryStorage();
    public final FakePrescriptionReader reader = new FakePrescriptionReader();
    public final FakeSpeech speech = new FakeSpeech();
    /** Lunes 14 de diciembre de 2026, 9:00. */
    public final SettableClock clock = new SettableClock(at(14, 9, 0));

    private final DoseScheduleCalculator calculator = new DoseScheduleCalculator();
    private final MedicineMatcher matcher = new MedicineMatcher();
    private final PhraseBuilder phraseBuilder = new PhraseBuilder();
    private final VoiceService voice = new VoiceService(speech, storage);

    public final ReadPrescriptionUseCase read = new ReadPrescriptionService(
            prescriptions, storage, reader, matcher, phraseBuilder, voice, clock);
    public final ConfirmPrescriptionUseCase confirm = new ConfirmPrescriptionService(
            prescriptions, calculator, matcher, phraseBuilder, voice, clock);
    public final FindPrescriptionUseCase find = new FindPrescriptionService(
            prescriptions, doses, calculator, phraseBuilder, voice, clock);
    public final GetCurrentDoseUseCase currentDose = new GetCurrentDoseService(
            prescriptions, doses, calculator, phraseBuilder, voice, clock);
    public final RegisterDoseUseCase registerDose = new RegisterDoseService(
            prescriptions, doses, calculator, clock);
    public final FindDosesUseCase doseHistory = new FindDosesService(
            prescriptions, doses, calculator, clock);

    /** Los mismos datos con la hora de otra zona, como lo hace Dependencies en cada petición. */
    public UseCases useCasesIn(ZoneId zone) {
        Clock local = clock.withZone(zone);
        return new UseCases(
                new RequestPhotoUploadService(storage),
                new ReadPrescriptionService(prescriptions, storage, reader, matcher, phraseBuilder, voice, local),
                new ConfirmPrescriptionService(prescriptions, calculator, matcher, phraseBuilder, voice, local),
                new FindPrescriptionService(prescriptions, doses, calculator, phraseBuilder, voice, local),
                new GetCurrentDoseService(prescriptions, doses, calculator, phraseBuilder, voice, local),
                new RegisterDoseService(prescriptions, doses, calculator, local),
                new FindDosesService(prescriptions, doses, calculator, local));
    }

    public PrescriptionReading read(String prescriptionId, MedicineReading... medicines) {
        storage.uploadPhoto(USER, prescriptionId);
        reader.willRead(new ReadingResult(List.of(medicines), null));
        return read.execute(USER, prescriptionId, 1);
    }

    /** Dice que "Sí, es correcto" sin haber respondido todavía ninguna pregunta. */
    public PrescriptionConfirmation readAndConfirm(String prescriptionId, MedicineReading... medicines) {
        read(prescriptionId, medicines);
        return confirm(prescriptionId, ChangeAnswer.NOT_ASKED);
    }

    /** La primera toma es a las próximas 2 de la tarde. */
    public PrescriptionConfirmation confirm(String prescriptionId, ChangeAnswer answer) {
        return confirm(prescriptionId, null, answer);
    }

    public PrescriptionConfirmation confirm(String prescriptionId, String replacedPrescriptionId,
            ChangeAnswer answer) {
        return confirm.execute(USER, prescriptionId, replacedPrescriptionId, answer, nextTwoPm());
    }

    public PrescriptionConfirmation confirmStartingAt(String prescriptionId, LocalDateTime firstDoseAt) {
        return confirm.execute(USER, prescriptionId, null, ChangeAnswer.NOT_ASKED, firstDoseAt);
    }

    /** La de hoy cuenta mientras todavía se pueda marcar. */
    private LocalDateTime nextTwoPm() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime today = now.toLocalDate().atTime(14, 0);
        return today.isBefore(now.minus(Medicine.DOSE_WINDOW)) ? today.plusDays(1) : today;
    }

    public Prescription saved(String prescriptionId) {
        return prescriptions.findById(USER, prescriptionId).orElseThrow();
    }

    public Medicine savedMedicine(String prescriptionId) {
        return saved(prescriptionId).medicines().getFirst();
    }

    /** Nombres de las medicinas activas en todas las recetas. */
    public List<String> activeNames() {
        return prescriptions.findActive(USER).stream()
                .flatMap(prescription -> prescription.activeMedicines().stream())
                .map(Medicine::name)
                .toList();
    }

    /** Una pastilla durante 5 días. */
    public static MedicineReading every(int hours, String name) {
        return every(hours, name, "1 tab");
    }

    public static MedicineReading every(int hours, String name, String dose) {
        return new MedicineReading(high(name), high(dose), high("VO"), high(MedicineForm.PILL),
                high(new Frequency("cada " + hours + " horas", hours, null, List.of(), false)), high(5),
                Field.absent());
    }

    public static MedicineReading timesPerDay(int times, String name) {
        MedicineReading medicine = every(8, name);
        return new MedicineReading(medicine.name(), medicine.dose(), medicine.route(), medicine.form(),
                high(new Frequency(times + " veces al día", null, times, List.of(), false)),
                medicine.durationDays(), medicine.instructions());
    }

    public static MedicineReading withInstructions(MedicineReading medicine, String instructions) {
        return new MedicineReading(medicine.name(), medicine.dose(), medicine.route(), medicine.form(),
                medicine.frequency(), medicine.durationDays(), high(instructions));
    }

    public static MedicineReading withRoute(MedicineReading medicine, String route) {
        return new MedicineReading(medicine.name(), medicine.dose(), high(route), medicine.form(),
                medicine.frequency(), medicine.durationDays(), medicine.instructions());
    }

    public static LocalDateTime at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 12, day, hour, minute);
    }

    private static <T> Field<T> high(T value) {
        return new Field<>(value, Confidence.HIGH);
    }
}
