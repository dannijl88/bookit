package com.dani.bookit.exceptions;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsScheduleOverlapTo409Conflict(){

        ResponseEntity<String> response = handler.handleScheduleOverlapException(
                new ScheduleOverlapException("Slot not available"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isEqualTo("Slot not available");
    }

    @Test
    void mapsDataIntegrityViolationTo409Conflict(){

        ResponseEntity<String> response = handler.handleDataIntegrity(
                new DataIntegrityViolationException("duplicate slug"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }
}
