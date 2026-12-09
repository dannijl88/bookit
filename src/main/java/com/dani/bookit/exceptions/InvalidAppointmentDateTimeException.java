package com.dani.bookit.exceptions;

public class InvalidAppointmentDateTimeException extends RuntimeException {

    public InvalidAppointmentDateTimeException(String message) {
        super(message);
    }
}
