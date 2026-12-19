package com.dani.bookit.exceptions;

public class ResourceAlreadyInUseException extends RuntimeException{

    private final String code;

    public ResourceAlreadyInUseException(String message){
        this("RESOURCE_CONFLICT", message);
    }

    public ResourceAlreadyInUseException(String code, String message){
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }

}
