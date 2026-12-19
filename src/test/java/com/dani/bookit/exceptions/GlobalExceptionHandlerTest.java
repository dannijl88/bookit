package com.dani.bookit.exceptions;

import com.dani.bookit.dto.ApiErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsScheduleOverlapTo409ConflictWithCode(){
        ResponseEntity<ApiErrorResponse> response = handler.handleScheduleOverlapException(
                new ScheduleOverlapException("SLOT_OCCUPIED", "Slot already occupied"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo("SLOT_OCCUPIED");
        assertThat(response.getBody().getMessage()).isEqualTo("Slot already occupied");
    }

    @Test
    void mapsLegacyScheduleOverlapToDefaultCode(){
        ResponseEntity<ApiErrorResponse> response = handler.handleScheduleOverlapException(
                new ScheduleOverlapException("Slot not available"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().getCode()).isEqualTo("SCHEDULE_OVERLAP");
        assertThat(response.getBody().getMessage()).isEqualTo("Slot not available");
    }

    @Test
    void mapsInvalidPhoneTo400WithCode(){
        ResponseEntity<ApiErrorResponse> response = handler.handleInvalidPhone(
                new InvalidPhoneException("Invalid phone"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo("INVALID_PHONE");
        assertThat(response.getBody().getMessage()).isEqualTo("Invalid phone");
    }

    @Test
    void mapsDataIntegrityViolationTo409Conflict(){
        ResponseEntity<ApiErrorResponse> response = handler.handleDataIntegrity(
                new DataIntegrityViolationException("duplicate slug"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().getCode()).isEqualTo("DATA_INTEGRITY_VIOLATION");
    }
}
