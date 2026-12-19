/**
 * Traducción de errores del backend a mensajes claros en español.
 *
 * El backend devuelve un cuerpo estructurado `{ code, message, fieldErrors? }`
 * donde `code` es estable y `message` es texto técnico en inglés. El frontend
 * prioriza `code`; si habla con una versión antigua del backend (texto plano),
 * sigue funcionando el mapa de mensajes legados.
 */
const CODE_MESSAGES = {
  ACCESS_DENIED: 'No tienes permiso para esta acción.',
  BAD_CREDENTIALS: 'Email o contraseña incorrectos.',
  AUTHENTICATION_ERROR: 'Tu sesión ha caducado. Vuelve a iniciar sesión.',
  EMAIL_IN_USE: 'Ya existe una cuenta con ese email.',
  ROLE_NOT_ALLOWED: 'Ese tipo de cuenta no se puede registrar.',
  REVIEW_ALREADY_EXISTS: 'Esta cita ya tiene una reseña.',
  APPOINTMENT_NOT_COMPLETED: 'Solo puedes reseñar citas completadas.',
  APPOINTMENT_DATE_IN_PAST: 'Esa fecha ya ha pasado. Elige un día y una hora futuros.',
  APPOINTMENT_TIME_NOT_ALIGNED: 'Elige una hora en múltiplos de 5 minutos.',
  APPOINTMENT_OUTSIDE_SCHEDULE:
    'Esa hora queda fuera del turno del profesional. Elige otra hora u otro día.',
  APPOINTMENT_SLOT_OCCUPIED: 'Ese horario acaba de ocuparse. Elige otra hora.',
  APPOINTMENT_SLOT_BLOCKED: 'Ese horario está bloqueado por el negocio. Elige otra hora.',
  APPOINTMENT_SLOT_NOT_ALIGNED: 'Elige una de las horas disponibles que te mostramos.',
  APPOINTMENT_COMPLETED_CANNOT_CANCEL: 'Las citas completadas no se pueden cancelar.',
  INVALID_STATUS_TRANSITION: 'No se puede hacer ese cambio de estado en la cita.',
  AVAILABILITY_PAST_DATE: 'Esa fecha ya ha pasado. Elige un día a partir de hoy.',
  EMPLOYEE_NOT_FOUND: 'No encontramos a ese profesional.',
  EMPLOYEE_INACTIVE: 'Ese profesional no está disponible ahora mismo.',
  SERVICE_NOT_FOUND: 'No encontramos ese servicio.',
  SERVICE_INACTIVE: 'Ese servicio ya no está disponible.',
  BUSINESS_NOT_FOUND: 'No encontramos ese negocio.',
  BUSINESS_INACTIVE: 'Ese negocio no está disponible ahora mismo.',
  SERVICE_BUSINESS_MISMATCH: 'Ese servicio no pertenece al negocio del profesional.',
  SERVICE_NOT_OFFERED_BY_EMPLOYEE: 'Ese profesional no ofrece el servicio elegido.',
  SERVICE_EMPLOYEES_REQUIRED: 'Elige al menos un profesional que ofrezca este servicio.',
  SCHEDULE_OVERLAP: 'Ese tramo se solapa con un horario que ya existe.',
  INVALID_SCHEDULE_COPY:
    'No se pueden copiar los turnos a esos días. Revisa el día de origen y los destinos.',
  SOURCE_DAY_EMPTY: 'El día de origen no tiene turnos que copiar.',
  SCHEDULE_OVERWRITE_REQUIRED:
    'Algún día destino ya tiene turnos. Confirma si quieres sustituirlos.',
  INVALID_SCHEDULE_RANGE: 'La hora de fin debe ser posterior a la hora de inicio.',
  INVALID_BUSINESS_SETTINGS: 'Revisa los ajustes de la agenda: hay un valor no permitido.',
  INVALID_PHONE:
    'El teléfono no es válido. Escribe 9 dígitos españoles (empieza por 6, 7, 8 o 9) o un número internacional que empiece por +.',
  INVALID_BUSINESS_SCHEDULE:
    'El horario de apertura no es válido: revisa que cada tramo termine después de empezar y que no se solapen.',
  INVALID_OPENING_HOURS: 'Indica al menos un turno de apertura o un horario en texto.',
  INVALID_SLOT_STEP:
    'El intervalo de inicio debe ser de 5, 10, 15, 20, 30 o 60 minutos.',
  INVALID_APPOINTMENT_MARGIN:
    'El margen entre citas debe ser de 0, 5, 10, 15 o 30 minutos.',
  INVALID_SERVICE_DURATION: 'La duración debe ser de al menos 5 minutos y en múltiplos de 5.',
  INVALID_SLUG: 'Usa solo minúsculas, números y guiones simples en el enlace.',
  SLUG_RESERVED: 'Ese enlace está reservado. Elige otro.',
  SLUG_IN_USE: 'Ese enlace ya está en uso. Elige otro.',
  INVALID_AGENDA_RANGE: 'El rango de fechas de la agenda no es válido.',
  AGENDA_RANGE_TOO_LONG: 'La agenda admite como máximo 14 días de un vistazo.',
  INVALID_APPOINTMENT_DATETIME: 'La fecha u hora de la cita no es válida.',
  INVALID_APPOINTMENT_STATUS: 'El estado de la cita no es válido.',
  VALIDATION_ERROR: 'Hay algún dato del formulario que no es válido. Revísalo.',
  MALFORMED_REQUEST: 'No hemos podido leer los datos enviados. Inténtalo de nuevo.',
  MISSING_PARAMETER: 'Faltan datos obligatorios para completar la operación.',
  INVALID_PARAMETER: 'Algún dato de la solicitud no tiene un formato válido.',
  NOT_FOUND: 'No hemos encontrado lo que buscabas.',
  RESOURCE_CONFLICT: 'Ese recurso ya existe o entra en conflicto con otro.',
  DATA_INTEGRITY_VIOLATION: 'Ese cambio entra en conflicto con datos que ya existen.',
  INTERNAL_ERROR: 'Error interno del servidor. Vuelve a intentarlo en unos segundos.',
}

const FRIENDLY_MESSAGES = {
  // Mensajes legados en texto plano (compatibilidad con versiones anteriores).
  "appointment time is outside the professional's schedule":
    'Esa hora queda fuera del turno del profesional. Elige otra hora u otro día.',
  'slot already occupied by another appointment':
    'Ese horario acaba de ocuparse. Elige otra hora.',
  'slot blocked by the business':
    'Ese horario está bloqueado por el negocio. Elige otra hora.',
  'start time does not match an available slot':
    'Elige una de las horas disponibles que te mostramos.',
  'slot not available': 'Ese horario acaba de ocuparse. Elige otra hora.',
  'this schedule overlaps with existing schedule':
    'Ese tramo se solapa con un horario que ya existe.',
  'appointment status not completed': 'Solo puedes reseñar citas completadas.',
  'email already in use': 'Ya existe una cuenta con ese email.',
  'user already exists': 'Ya existe una cuenta con ese email.',
  'review already exists': 'Esta cita ya tiene una reseña.',
  'completed appointments cannot be cancelled': 'Las citas completadas no se pueden cancelar.',
  'appointment date must be in the future':
    'Esa fecha ya ha pasado. Elige un día y una hora futuros.',
  'appointment time must be a multiple of 5 minutes':
    'Elige una hora en múltiplos de 5 minutos.',
  'cannot check availability for a past date':
    'Esa fecha ya ha pasado. Elige un día a partir de hoy.',
  'employee is not active': 'Ese profesional no está disponible ahora mismo.',
  'service offering is not active': 'Ese servicio ya no está disponible.',
  'business is not active': 'Ese negocio no está disponible ahora mismo.',
  'the service does not belong to the same business':
    'Ese servicio no pertenece al negocio del profesional.',
  'endtime must be after starttime': 'La hora de fin debe ser posterior a la hora de inicio.',
  'must not be blank': 'Este campo es obligatorio.',
  'must not be null': 'Este campo es obligatorio.',
  'must be greater than or equal to': 'El valor es demasiado bajo.',
  'must be less than or equal to': 'El valor es demasiado alto.',
}

const OFFLINE_MESSAGE =
  'No hemos podido conectar con el servidor. Si el backend lleva un rato inactivo, ' +
  'puede tardar hasta un minuto en despertar: espera un momento y vuelve a intentarlo.'

function normalize(message) {
  const key = String(message || '').trim().toLowerCase()
  if (!key) return null
  for (const [needle, friendly] of Object.entries(FRIENDLY_MESSAGES)) {
    if (key.includes(needle)) return friendly
  }
  return String(message).trim()
}

function messageFromBody(data) {
  if (!data) return null
  if (typeof data === 'string') return normalize(data) || null
  if (typeof data !== 'object') return null
  if (typeof data.code === 'string' && CODE_MESSAGES[data.code]) {
    return CODE_MESSAGES[data.code]
  }
  return normalize(data.message || data.error || data.detail) || null
}

/**
 * Devuelve siempre un mensaje en español y presentable para el usuario.
 * @param {unknown} error error de axios
 * @param {string} fallback texto a usar si no hay nada aprovechable
 */
export function extractApiError(error, fallback = 'Ha ocurrido un error inesperado.') {
  if (!error) return fallback

  // Sin respuesta => red caída, CORS, o timeout.
  if (!error.response) {
    if (error.code === 'ECONNABORTED') {
      return 'La petición ha tardado demasiado. El servidor puede estar despertando; vuelve a intentarlo en unos segundos.'
    }
    return OFFLINE_MESSAGE
  }

  const { status, data } = error.response

  if (status === 401) {
    return String(error.config?.url || '').includes('/api/auth/login')
      ? 'Email o contraseña incorrectos.'
      : 'Tu sesión ha caducado. Vuelve a iniciar sesión.'
  }
  if (status === 403) {
    const fromBody = messageFromBody(data)
    if (fromBody && fromBody !== 'You don\'t have permission') return fromBody
    return 'No tienes permiso para esta acción.'
  }
  if (status === 500) return 'Error interno del servidor. Vuelve a intentarlo en unos segundos.'

  const fromBody = messageFromBody(data)
  if (fromBody) return fromBody

  if (status === 404) return 'No hemos encontrado lo que buscabas.'
  if (status === 409) return 'Ese recurso ya existe o entra en conflicto con otro.'

  return fallback
}

/** Marcar los campos de un formulario a partir del error de axios. */
export function fieldErrorsFromApi(error) {
  const data = error?.response?.data
  if (!data || typeof data !== 'object' || Array.isArray(data)) return {}
  const source =
    data.fieldErrors && typeof data.fieldErrors === 'object' && !Array.isArray(data.fieldErrors)
      ? data.fieldErrors
      : data
  const out = {}
  for (const [key, value] of Object.entries(source)) {
    if (['code', 'message', 'error', 'detail'].includes(key)) continue
    if (typeof value === 'string') out[key] = normalize(value) || value
  }
  return out
}
