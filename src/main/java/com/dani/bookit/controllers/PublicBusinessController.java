package com.dani.bookit.controllers;

import com.dani.bookit.dto.BusinessResponseDto;
import com.dani.bookit.services.BusinessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/businesses")
@RequiredArgsConstructor
@Tag(name = "Public businesses", description = "Fichas públicas de negocios")
public class PublicBusinessController {

    private final BusinessService service;

    @GetMapping("/{slug}")
    @Operation(summary = "Obtener negocio por slug",
            description = "Devuelve la ficha pública de un negocio activo a partir de su enlace estable")
    @ApiResponse(responseCode = "200", description = "Negocio obtenido correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado o desactivado")
    public ResponseEntity<BusinessResponseDto> getBusinessBySlug(@PathVariable String slug){
        return ResponseEntity.ok(service.findBySlug(slug));
    }

}
