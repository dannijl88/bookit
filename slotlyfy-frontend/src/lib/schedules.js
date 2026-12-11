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
