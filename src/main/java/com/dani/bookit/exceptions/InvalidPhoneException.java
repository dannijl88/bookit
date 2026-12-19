package com.dani.bookit.exceptions;

/** Telefono con formato no valido. Codigo estable: INVALID_PHONE. */
public class InvalidPhoneException extends RuntimeException {

    private final String code = "INVALID_PHONE";

    public InvalidPhoneException(String message) {
        super(message);
    }

    public String getCode() {
        return code;
    }

}
