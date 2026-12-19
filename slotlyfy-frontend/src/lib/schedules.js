/* Turnos semanales: el backend serializa DayOfWeek como MONDAY..SUNDAY. */

export const WEEKDAY_KEYS = [
  'SUNDAY',
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
]

/** Clave del backend para la fecha local del navegador. */
export function weekdayKey(date) {
  return WEEKDAY_KEYS[date.getDay()]
}

/**
 * Días de la semana con algún turno. Un conjunto vacío significa "no hay
 * información de horario", no "ningún día trabaja": el llamador decide si
 * debe atenuar días o mantener el comportamiento anterior.
 */
export function workingWeekdays(schedules) {
  const list = Array.isArray(schedules) ? schedules : []
  return new Set(list.map((schedule) => schedule?.dayOfWeek).filter(Boolean))
}

export function isWorkingDay(date, workingDays) {
  if (!workingDays || workingDays.size === 0) return true
  return workingDays.has(weekdayKey(date))
}

/* ------------------------------------------------------- horas de turnos */

function pad2(value) {
  return String(value).padStart(2, '0')
}

export function minutesToTimeValue(totalMinutes) {
  const safe = ((Number(totalMinutes) % (24 * 60)) + 24 * 60) % (24 * 60)
  return `${pad2(Math.floor(safe / 60))}:${pad2(safe % 60)}`
}

/** Opciones para selectores de hora (por defecto cada 15 minutos). */
export function buildTimeOptions(stepMinutes = 15) {
  const step =
    Number.isInteger(stepMinutes) && stepMinutes > 0 && stepMinutes < 24 * 60 ? stepMinutes : 15
  const options = []
  for (let minutes = 0; minutes < 24 * 60; minutes += step) {
    options.push(minutesToTimeValue(minutes))
  }
  return options
}

export function timeValueToMinutes(value) {
  const match = /^(\d{1,2}):(\d{2})/.exec(String(value || ''))
  if (!match) return null
  const hours = Number(match[1])
  const minutes = Number(match[2])
  if (hours < 0 || hours > 23 || minutes < 0 || minutes > 59) return null
  return hours * 60 + minutes
}

/** Dos turnos [startA, endA) y [startB, endB) se solapan si comparten tiempo. */
export function shiftsOverlap(startA, endA, startB, endB) {
  const aStart = timeValueToMinutes(startA)
  const aEnd = timeValueToMinutes(endA)
  const bStart = timeValueToMinutes(startB)
  const bEnd = timeValueToMinutes(endB)
  if (aStart == null || aEnd == null || bStart == null || bEnd == null) return false
  return aStart < bEnd && bStart < aEnd
}

/** Valida los datos minimos para copiar turnos de un dia a otros. */
export function validateScheduleCopy({ sourceDay, targetDays, schedules }) {
  if (!sourceDay) return 'Elige el día que quieres copiar.'
  if (!workingWeekdays(schedules).has(sourceDay)) {
    return 'El día de origen no tiene turnos que copiar. Elige otro día.'
  }
  const targets = Array.isArray(targetDays) ? targetDays.filter(Boolean) : []
  if (targets.length === 0) return 'Elige al menos un día destino.'
  if (targets.includes(sourceDay)) {
    return 'El día de origen no puede ser también destino.'
  }
  return null
}

/**
 * Devuelve los dias destino (en el orden recibido) que ya tienen turnos y que
 * por tanto se sobrescribirian al copiar. Sirve para pedir confirmacion justo
 * antes de guardar.
 */
export function daysNeedingOverwrite(targetDays, schedules) {
  const existing = workingWeekdays(schedules)
  const list = Array.isArray(targetDays) ? targetDays : []
  return [...new Set(list)].filter((day) => existing.has(day))
}
