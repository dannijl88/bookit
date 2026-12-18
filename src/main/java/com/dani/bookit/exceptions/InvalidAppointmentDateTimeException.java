package com.dani.bookit.exceptions;

public class InvalidAppointmentDateTimeException extends RuntimeException {

    private final String code;

    public InvalidAppointmentDateTimeException(String message) {
        this("INVALID_APPOINTMENT_DATETIME", message);
    }

    public InvalidAppointmentDateTimeException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
