package com.mediai.senior.domain.exceptions;

/// El archivo pesa demasiado o no es una foto. No indica si la receta es legible.
public class InvalidPhotoException extends RuntimeException {

    public InvalidPhotoException(String message) {
        super(message);
    }
}
