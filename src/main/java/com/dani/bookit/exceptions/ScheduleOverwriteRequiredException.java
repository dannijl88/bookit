package com.dani.bookit.exceptions;

/** Algun dia destino de la copia ya tiene turnos y falta confirmar el reemplazo. */
public class ScheduleOverwriteRequiredException extends RuntimeException {

    private final String code;

    public ScheduleOverwriteRequiredException(String message) {
        super(message);
        this.code = "SCHEDULE_OVERWRITE_REQUIRED";
    }

    public String getCode() {
        return code;
    }

}
