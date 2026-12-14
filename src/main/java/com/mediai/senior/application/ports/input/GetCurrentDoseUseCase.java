package com.mediai.senior.application.ports.input;

import com.mediai.senior.application.results.CurrentDose;

public interface GetCurrentDoseUseCase {

    CurrentDose execute(String userId);
}
