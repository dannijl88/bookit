package com.dani.bookit.util;

/**
 * Normaliza numeros de telefono para guardarlos y compararlos siempre igual.
 *
 * Reglas (las mismas que usara el antiabuso de G3b): elimina espacios (incluido
 * el espacio duro) y guiones, y quita el prefijo +34. No toca otros prefijos
 * internacionales.
 */
public final class PhoneNormalizer {

    private PhoneNormalizer() {
    }

    public static String normalize(String phone) {
        if (phone == null) {
            return null;
        }
        String normalized = phone.replaceAll("[\\s\\u00A0\\-]", "");
        if (normalized.startsWith("+34")) {
            normalized = normalized.substring(3);
        }
        return normalized;
    }

}
