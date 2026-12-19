package com.dani.bookit.exceptions;

/** Error de negocio al copiar turnos entre dias del horario semanal. */
public class ScheduleOperationException extends RuntimeException {

    private final String code;

    public ScheduleOperationException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }

}
