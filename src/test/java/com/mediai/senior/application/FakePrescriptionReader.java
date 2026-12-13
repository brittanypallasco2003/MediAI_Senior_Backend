package com.mediai.senior.application;

import com.mediai.senior.application.ports.output.PrescriptionReaderPort;
import com.mediai.senior.domain.valueobjects.ReadingResult;

public final class FakePrescriptionReader implements PrescriptionReaderPort {

    private ReadingResult result;
    private int calls;

    public void willRead(ReadingResult newResult) {
        result = newResult;
    }

    @Override
    public ReadingResult read(byte[] photo) {
        calls++;
        return result;
    }

    public int calls() {
        return calls;
    }
}
