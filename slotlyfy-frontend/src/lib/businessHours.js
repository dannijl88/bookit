import { DAYS_OF_WEEK } from './domain.js'
import { timeValueToMinutes } from './schedules.js'

/** Normaliza "09:00:00" / "09:00" a "HH:mm" para los selectores. */
export function normalizeTimeValue(value) {
  const match = /^(\d{1,2}):(\d{2})/.exec(String(value || ''))
  if (!match) return ''
  return `${String(Number(match[1])).padStart(2, '0')}:${match[2]}`
}

/** Convierte los turnos que devuelve el backend al formato de edicion. */
export function normalizeBusinessShifts(shifts) {
  if (!Array.isArray(shifts)) return []
  return shifts
    .filter((shift) => shift && shift.dayOfWeek)
    .map((shift) => ({
      dayOfWeek: shift.dayOfWeek,
      startTime: normalizeTimeValue(shift.startTime),
      endTime: normalizeTimeValue(shift.endTime),
    }))
}

export function shiftsForDay(shifts, dayOfWeek) {
  const list = Array.isArray(shifts) ? shifts : []
  return list
    .filter((shift) => shift?.dayOfWeek === dayOfWeek)
    .sort((a, b) => timeValueToMinutes(a.startTime) - timeValueToMinutes(b.startTime))
}

function rangesOverlap(startA, endA, startB, endB) {
  const aStart = timeValueToMinutes(startA)
  const aEnd = timeValueToMinutes(endA)
  const bStart = timeValueToMinutes(startB)
  const bEnd = timeValueToMinutes(endB)
  if (aStart == null || aEnd == null || bStart == null || bEnd == null) return false
  return aStart < bEnd && bStart < aEnd
}

/**
 * Devuelve el primer problema de los turnos de apertura (formato, rango u
 * solape en el mismo dia), o null si son validos.
 */
export function validateBusinessShifts(shifts) {
  const list = Array.isArray(shifts) ? shifts : []
  for (const shift of list) {
    const start = timeValueToMinutes(shift?.startTime)
    const end = timeValueToMinutes(shift?.endTime)
    if (!shift?.dayOfWeek || start == null || end == null) {
      return 'Elige una hora de inicio y una hora de fin para cada turno.'
    }
    if (end <= start) {
      const day = DAYS_OF_WEEK.find((item) => item.value === shift.dayOfWeek)?.label || ''
      return `En ${day}, la hora de fin debe ser posterior a la hora de inicio.`
    }
  }
  for (const day of DAYS_OF_WEEK) {
    const dayShifts = shiftsForDay(list, day.value)
    for (let index = 0; index < dayShifts.length; index += 1) {
      for (let other = index + 1; other < dayShifts.length; other += 1) {
        if (
          rangesOverlap(
            dayShifts[index].startTime,
            dayShifts[index].endTime,
            dayShifts[other].startTime,
            dayShifts[other].endTime,
          )
        ) {
          return `En ${day.label}, dos turnos se solapan. Ajusta las horas para que no compartan tiempo.`
        }
      }
    }
  }
  return null
}

/** Resumen legado para guardar en openingHours si el negocio no lo envia. */
export function summarizeBusinessShifts(shifts) {
  const list = Array.isArray(shifts) ? shifts : []
  const parts = []
  for (const day of DAYS_OF_WEEK) {
    const dayShifts = shiftsForDay(list, day.value)
    if (dayShifts.length === 0) continue
    const ranges = dayShifts
      .map((shift) => `${shift.startTime}-${shift.endTime}`)
      .join(', ')
    parts.push(`${day.short} ${ranges}`)
  }
  return parts.join('; ')
}

/**
 * Etiqueta corta para la cabecera publica. Si no hay turnos estructurados
 * devuelve el texto libre legado.
 */
export function formatBusinessHoursSummary(shifts, fallback = '') {
  const list = Array.isArray(shifts) ? shifts : []
  if (list.length === 0) return fallback || ''
  const groups = []
  for (const day of DAYS_OF_WEEK) {
    const dayShifts = shiftsForDay(list, day.value)
    const signature = dayShifts
      .map((shift) => `${shift.startTime}-${shift.endTime}`)
      .join(', ')
    const last = groups[groups.length - 1]
    if (last && last.signature === signature) {
      last.end = day.short
    } else {
      groups.push({ start: day.short, end: day.short, signature })
    }
  }
  return groups
    .map((group) => {
      const label = group.start === group.end ? group.start : `${group.start}-${group.end}`
      return group.signature ? `${label} ${group.signature}` : `${label} cerrado`
    })
    .join(' · ')
}

/** Un turno de profesional cabe en el horario de apertura si esta contenido. */
export function isShiftInsideBusinessHours(employeeShift, businessShifts) {
  const business = Array.isArray(businessShifts) ? businessShifts : []
  if (business.length === 0) return true
  const eStart = timeValueToMinutes(employeeShift?.startTime)
  const eEnd = timeValueToMinutes(employeeShift?.endTime)
  if (eStart == null || eEnd == null) return true
  return business.some((shift) => {
    if (shift?.dayOfWeek !== employeeShift?.dayOfWeek) return false
    const bStart = timeValueToMinutes(shift.startTime)
    const bEnd = timeValueToMinutes(shift.endTime)
    if (bStart == null || bEnd == null) return false
    return bStart <= eStart && eEnd <= bEnd
  })
}

/**
 * Lista los turnos de profesionales que caen fuera del horario de apertura
 * del negocio. Solo es un aviso informativo: nunca modifica la disponibilidad.
 */
export function findShiftsOutsideBusinessHours(businessShifts, employeeSchedules) {
  const business = Array.isArray(businessShifts) ? businessShifts : []
  if (business.length === 0) return []
  const outside = []
  for (const entry of Array.isArray(employeeSchedules) ? employeeSchedules : []) {
    const schedules = Array.isArray(entry?.schedules) ? entry.schedules : []
    for (const shift of schedules) {
      if (!isShiftInsideBusinessHours(shift, business)) {
        outside.push({
          employeeId: entry?.employeeId,
          employeeName: entry?.employeeName || 'Profesional',
          shift,
        })
      }
    }
  }
  return outside
}
