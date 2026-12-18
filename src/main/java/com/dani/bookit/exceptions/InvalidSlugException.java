package com.dani.bookit.exceptions;

public class InvalidSlugException extends RuntimeException {

    private final String code;

    public InvalidSlugException(String message) {
        this("INVALID_SLUG", message);
    }

    public InvalidSlugException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }

}
