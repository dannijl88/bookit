package com.dani.bookit.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Obtiene la IP del cliente según una estrategia configurable.
 *
 * <ul>
 *   <li>{@code REMOTE_ADDR} (por defecto): IP de la conexión TCP.</li>
 *   <li>{@code CF_CONNECTING_IP}: cabecera {@code CF-Connecting-IP}, para
 *       cuando el backend está detrás de Cloudflare.</li>
 *   <li>{@code XFF_RIGHTMOST}: entrada de {@code X-Forwarded-For} contando
 *       desde la DERECHA según {@code XFF_TRUSTED_PROXY_COUNT}. Nunca se usa
 *       la primera entrada, porque el cliente puede falsificarla.</li>
 * </ul>
 *
 * En todos los casos, si la cabecera elegida falta o no es válida se cae a
 * {@code remoteAddr}. Solo tiene sentido confiar en estas cabeceras cuando el
 * backend no es accesible directamente, porque en ese caso el cliente podría
 * enviarlas falsificadas.
 */
@Component
public class ClientIpResolver {

    private static final String CF_CONNECTING_IP_HEADER = "CF-Connecting-IP";
    private static final String X_FORWARDED_FOR_HEADER = "X-Forwarded-For";

    private final Strategy strategy;
    private final int xffTrustedProxyCount;

    public ClientIpResolver(
            @Value("${app.security.ip-strategy:REMOTE_ADDR}") String strategy,
            @Value("${app.security.xff-trusted-proxy-count:1}") int xffTrustedProxyCount) {
        this.strategy = Strategy.from(strategy);
        this.xffTrustedProxyCount = xffTrustedProxyCount;
    }

    public String resolve(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();

        return switch (strategy) {
            case REMOTE_ADDR -> remoteAddr;
            case CF_CONNECTING_IP -> nonBlankOrFallback(request.getHeader(CF_CONNECTING_IP_HEADER), remoteAddr);
            case XFF_RIGHTMOST -> resolveFromXForwardedFor(request, remoteAddr);
        };
    }

    public Strategy getStrategy() {
        return strategy;
    }

    private String resolveFromXForwardedFor(HttpServletRequest request, String remoteAddr) {
        if (xffTrustedProxyCount < 1) {
            return remoteAddr;
        }

        String forwardedFor = request.getHeader(X_FORWARDED_FOR_HEADER);
        if (forwardedFor == null || forwardedFor.isBlank()) {
            return remoteAddr;
        }

        List<String> entries = Arrays.stream(forwardedFor.split(","))
                .map(String::trim)
                .filter(entry -> !entry.isEmpty())
                .toList();

        if (entries.size() < xffTrustedProxyCount) {
            return remoteAddr;
        }

        // Se cuenta desde la derecha: la última entrada la añade el proxy más
        // cercano y las de la izquierda pueden venir falsificadas por el cliente.
        return entries.get(entries.size() - xffTrustedProxyCount);
    }

    private String nonBlankOrFallback(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }

    public enum Strategy {
        REMOTE_ADDR,
        CF_CONNECTING_IP,
        XFF_RIGHTMOST;

        static Strategy from(String value) {
            if (value == null || value.isBlank()) {
                return REMOTE_ADDR;
            }
            try {
                return valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException invalidStrategy) {
                return REMOTE_ADDR;
            }
        }
    }
}
