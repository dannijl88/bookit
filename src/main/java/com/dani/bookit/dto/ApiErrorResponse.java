package com.dani.bookit.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Map;

/**
 * Cuerpo comun de error de la API. `code` es estable y permite al frontend
 * traducir el mensaje sin depender del texto en ingles del backend.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ApiErrorResponse {

    private String code;
    private String message;

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private Map<String, String> fieldErrors;

    public ApiErrorResponse(String code, String message) {
        this.code = code;
        this.message = message;
    }

}
