package com.dani.bookit.util;

import com.dani.bookit.exceptions.InvalidPhoneException;

import java.util.regex.Pattern;

/**
 * Valida y normaliza telefonos al guardarlos.
 *
 * Reglas:
 * - Espana: 9 digitos que empiezan por 6, 7, 8 o 9, con o sin prefijo +34 o
 *   0034. Se guarda siempre como +34600123456.
 * - Internacional: empieza por + y tiene entre 8 y 15 digitos. Se guarda sin
 *   separadores.
 * - Se toleran espacios (incluido el espacio duro), puntos y guiones.
 * - Cualquier letra u otro formato se rechaza con INVALID_PHONE.
 *
 * Los telefonos antiguos que ya estan guardados no se migran: esta clase solo
 * actua al validar y guardar valores nuevos.
 */
public final class PhoneNormalizer {

    private static final Pattern SPANISH_LOCAL = Pattern.compile("^[6789]\\d{8}$");
    private static final Pattern INTERNATIONAL = Pattern.compile("^\\+\\d{8,15}$");

    private PhoneNormalizer() {
    }

    /**
     * Valida y normaliza el telefono. Devuelve null solo si la entrada es null
     * (util para datos legados opcionales); una cadena vacia o invalida lanza
     * InvalidPhoneException.
     */
    public static String normalize(String phone) {
        if (phone == null) {
            return null;
        }
        return normalizeOrThrow(phone);
    }

    /** Igual que normalize pero rechaza tambien null y lanza INVALID_PHONE. */
    public static String normalizeOrThrow(String phone) {
        if (phone == null) {
            throw invalidPhone();
        }
        String cleaned = phone.replaceAll("[\\s\\u00A0.\\-]", "");
        if (cleaned.isEmpty()) {
            throw invalidPhone();
        }
        if (cleaned.startsWith("+34")) {
            return normalizeSpanish(cleaned.substring(3));
        }
        if (cleaned.startsWith("0034")) {
            return normalizeSpanish(cleaned.substring(4));
        }
        if (cleaned.startsWith("+")) {
            if (INTERNATIONAL.matcher(cleaned).matches()) {
                return cleaned;
            }
            throw invalidPhone();
        }
        if (cleaned.startsWith("00")) {
            throw invalidPhone();
        }
        return normalizeSpanish(cleaned);
    }

    /** Indica si el valor se puede interpretar como un telefono valido. */
    public static boolean isValid(String phone) {
        if (phone == null) {
            return false;
        }
        try {
            normalizeOrThrow(phone);
            return true;
        } catch (InvalidPhoneException ex) {
            return false;
        }
    }

    private static String normalizeSpanish(String localOrEmpty) {
        if (!SPANISH_LOCAL.matcher(localOrEmpty).matches()) {
            throw invalidPhone();
        }
        return "+34" + localOrEmpty;
    }

    private static InvalidPhoneException invalidPhone() {
        return new InvalidPhoneException(
                "Phone must be a Spanish 9-digit number starting with 6, 7, 8 or 9, " +
                        "optionally prefixed with +34 or 0034, or an international number " +
                        "starting with + and 8 to 15 digits");
    }

}
