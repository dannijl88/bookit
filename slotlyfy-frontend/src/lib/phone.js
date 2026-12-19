/**
 * Validacion, normalizacion y formato de telefonos en el frontend.
 *
 * Las reglas son las mismas que aplica el backend (PhoneNormalizer):
 * - Espana: 9 digitos que empiezan por 6, 7, 8 o 9, con o sin +34 / 0034.
 * - Internacional: empieza por + y tiene entre 8 y 15 digitos.
 * - Se toleran espacios (incluido el espacio duro), puntos y guiones.
 * - Cualquier letra u otro formato se rechaza.
 * Al guardar se envia siempre en formato internacional sin separadores
 * (+34600123456). Al mostrar se formatea; si un telefono antiguo no cumple
 * las reglas, se muestra tal cual sin modificarlo.
 */

export const PHONE_FORMAT_ERROR =
  'Escribe un teléfono válido: 9 dígitos españoles (empieza por 6, 7, 8 o 9) o un número internacional que empiece por +.'

const SPANISH_LOCAL = /^[6789]\d{8}$/
const INTERNATIONAL = /^\+\d{8,15}$/

export function normalizePhone(value) {
  if (value == null) return null
  const cleaned = String(value).replace(/[\s\u00A0.-]/g, '')
  if (!cleaned) return null
  if (cleaned.startsWith('+34')) {
    const rest = cleaned.slice(3)
    return SPANISH_LOCAL.test(rest) ? `+34${rest}` : null
  }
  if (cleaned.startsWith('0034')) {
    const rest = cleaned.slice(4)
    return SPANISH_LOCAL.test(rest) ? `+34${rest}` : null
  }
  if (cleaned.startsWith('+')) {
    return INTERNATIONAL.test(cleaned) ? cleaned : null
  }
  if (cleaned.startsWith('00')) return null
  return SPANISH_LOCAL.test(cleaned) ? `+34${cleaned}` : null
}

export function isValidPhone(value) {
  return normalizePhone(value) != null
}

/** Devuelve el mensaje de error en espanol, o null si el telefono es valido. */
export function validatePhone(value, blankMessage = 'Escribe un teléfono de contacto.') {
  const raw = String(value ?? '').trim()
  if (!raw) return blankMessage
  return normalizePhone(raw) ? null : PHONE_FORMAT_ERROR
}

/**
 * Formato legible para mostrar: +34 600 123 456 para espanoles validos; los
 * internacionales ya normalizados se muestran tal cual; los valores antiguos
 * que no se pueden interpretar se devuelven sin tocar.
 */
export function formatPhoneDisplay(value) {
  if (value == null) return ''
  const raw = String(value).trim()
  if (!raw) return ''
  const normalized = normalizePhone(raw)
  if (!normalized) return raw
  if (normalized.startsWith('+34') && normalized.length === 12) {
    const digits = normalized.slice(3)
    return `+34 ${digits.slice(0, 3)} ${digits.slice(3, 6)} ${digits.slice(6)}`
  }
  return normalized
}

/** Valor para enlaces tel: (normalizado si es valido; si no, el texto tal cual). */
export function phoneHref(value) {
  if (value == null) return ''
  return normalizePhone(value) || String(value).trim()
}
