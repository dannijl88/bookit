package com.dani.bookit.exceptions;

public class InvalidAppointmentStatusException extends RuntimeException{

    private final String code;

    public InvalidAppointmentStatusException(String message){
        this("INVALID_APPOINTMENT_STATUS", message);
    }

    public InvalidAppointmentStatusException(String code, String message){
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
