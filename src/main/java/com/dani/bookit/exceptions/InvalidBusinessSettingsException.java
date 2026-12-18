package com.dani.bookit.exceptions;

public class InvalidBusinessSettingsException extends RuntimeException {

    private final String code;

    public InvalidBusinessSettingsException(String message) {
        this("INVALID_BUSINESS_SETTINGS", message);
    }

    public InvalidBusinessSettingsException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
