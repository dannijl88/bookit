package com.dani.bookit.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Obtiene la IP del cliente.
 *
 * Delante de un proxy de confianza (Render/Cloudflare) la IP real llega en la
 * primera entrada de X-Forwarded-For. Solo se lee esa cabecera cuando
 * app.security.trust-forwarded-headers=true: si el backend fuera accesible
 * directamente, un atacante podría enviar un X-Forwarded-For falso y esquivar
 * el rate limiting rotando IPs inventadas.
 */
@Component
public class ClientIpResolver {

    private final boolean trustForwardedHeaders;

    public ClientIpResolver(
            @Value("${app.security.trust-forwarded-headers:false}") boolean trustForwardedHeaders) {
        this.trustForwardedHeaders = trustForwardedHeaders;
    }

    public String resolve(HttpServletRequest request) {
        if (trustForwardedHeaders) {
            String forwardedFor = request.getHeader("X-Forwarded-For");
            if (forwardedFor != null && !forwardedFor.isBlank()) {
                String first = forwardedFor.split(",")[0].trim();
                if (!first.isEmpty()) {
                    return first;
                }
            }
        }
        return request.getRemoteAddr();
    }
}
