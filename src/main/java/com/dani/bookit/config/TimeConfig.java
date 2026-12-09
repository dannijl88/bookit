package com.dani.bookit.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Reloj de la aplicación.
 *
 * Los usuarios están en Europe/Madrid mientras que Render ejecuta la JVM en UTC.
 * Centralizar el reloj permite que el cálculo de disponibilidad, la validación
 * de citas futuras y los futuros recordatorios usen siempre la misma zona
 * horaria. En los tests se inyecta un Clock fijo.
 */
@Configuration
public class TimeConfig {

    @Bean
    public ZoneId appZoneId(@Value("${app.timezone:Europe/Madrid}") String timezone) {
        return ZoneId.of(timezone);
    }

    @Bean
    public Clock clock(ZoneId appZoneId) {
        return Clock.system(appZoneId);
    }
}
