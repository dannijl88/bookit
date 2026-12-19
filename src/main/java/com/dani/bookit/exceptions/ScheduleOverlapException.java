package com.dani.bookit.exceptions;

public class ScheduleOverlapException extends RuntimeException{

    private final String code;

    public ScheduleOverlapException(String message){
        this("SCHEDULE_OVERLAP", message);
    }

    public ScheduleOverlapException(String code, String message){
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
