package com.dani.bookit.exceptions;

public class AccessDeniedCustomException extends RuntimeException{

    private final String code;

    public AccessDeniedCustomException(String message){
        this("ACCESS_DENIED", message);
    }

    public AccessDeniedCustomException(String code, String message){
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
