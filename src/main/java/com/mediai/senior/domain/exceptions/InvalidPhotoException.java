package com.mediai.senior.domain.exceptions;

/** El archivo subido no se puede leer: pesa demasiado o no es una foto. No habla de lo que dice la receta. */
public class InvalidPhotoException extends RuntimeException {

    public InvalidPhotoException(String message) {
        super(message);
    }
}
