/**
 * Fechas y horas de negocio.
 *
 * El backend calcula "hoy", la disponibilidad y si una cita es futura con la
 * zona horaria del negocio (`business.timeZone`, por defecto Europe/Madrid).
 * El navegador puede estar en otra zona (o en UTC), así que aquí no usamos
 * `new Date().getDate()` ni `toISOString()` para decidir el día: trabajamos con
 * cadenas `YYYY-MM-DD` calculadas en la zona indicada.
 */
import { normalizeSlot, slotToShortTime } from './format.js'
import { WEEKDAY_KEYS } from './schedules.js'

export const DEFAULT_TIME_ZONE = 'Europe/Madrid'

const formatterCache = new Map()

function isSupportedTimeZone(timeZone) {
  try {
    new Intl.DateTimeFormat('en-GB', { timeZone }).format(new Date())
    return true
  } catch {
    return false
  }
}

export function normalizeTimeZone(timeZone) {
  const candidate = typeof timeZone === 'string' ? timeZone.trim() : ''
  if (candidate && isSupportedTimeZone(candidate)) return candidate
  return DEFAULT_TIME_ZONE
}

function getFormatter(timeZone) {
  const zone = normalizeTimeZone(timeZone)
  if (!formatterCache.has(zone)) {
    formatterCache.set(
      zone,
      new Intl.DateTimeFormat('en-GB', {
        timeZone: zone,
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
        hourCycle: 'h23',
      }),
    )
  }
  return formatterCache.get(zone)
}

export function partsInTimeZone(date, timeZone) {
  const parts = getFormatter(timeZone).formatToParts(date)
  const values = {}
  parts.forEach((part) => {
    if (part.type !== 'literal') values[part.type] = part.value
  })
  return {
    year: Number(values.year),
    month: Number(values.month),
    day: Number(values.day),
    hour: Number(values.hour),
    minute: Number(values.minute),
    second: Number(values.second),
  }
}

export function todayInTimeZone(timeZone, now = new Date()) {
  const { year, month, day } = partsInTimeZone(now, timeZone)
  return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
}

export function timeInTimeZone(timeZone, now = new Date()) {
  const { hour, minute, second } = partsInTimeZone(now, timeZone)
  return `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}:${String(second).padStart(2, '0')}`
}

function parseDateValue(value) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(value || ''))
  if (!match) return null
  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  const check = new Date(Date.UTC(year, month - 1, day))
  if (
    check.getUTCFullYear() !== year ||
    check.getUTCMonth() !== month - 1 ||
    check.getUTCDate() !== day
  ) {
    return null
  }
  return { year, month, day }
}

function buildDateValue(year, month, day) {
  return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
}

export function addDaysToDateValue(dateValue, days) {
  const parsed = parseDateValue(dateValue)
  if (!parsed) return null
  const date = new Date(Date.UTC(parsed.year, parsed.month - 1, parsed.day + days))
  return buildDateValue(date.getUTCFullYear(), date.getUTCMonth() + 1, date.getUTCDate())
}

export function weekdayKeyFromDateValue(dateValue) {
  const parsed = parseDateValue(dateValue)
  if (!parsed) return null
  const date = new Date(Date.UTC(parsed.year, parsed.month - 1, parsed.day))
  return WEEKDAY_KEYS[date.getUTCDay()]
}

/** Fecha local "de calendario" para formatear sin desplazamientos de zona. */
function localDateFromValue(dateValue) {
  const parsed = parseDateValue(dateValue)
  if (!parsed) return null
  return new Date(parsed.year, parsed.month - 1, parsed.day)
}

export function formatDateValueLong(dateValue) {
  const date = localDateFromValue(dateValue)
  if (!date) return '—'
  return date.toLocaleDateString('es-ES', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  })
}

export function buildDayOptions(todayValue, days = 14) {
  const base = parseDateValue(todayValue)
  if (!base) return []
  return Array.from({ length: days }, (_, index) => {
    const value = addDaysToDateValue(todayValue, index)
    const date = localDateFromValue(value)
    const utc = new Date(Date.UTC(base.year, base.month - 1, base.day + index))
    return {
      value,
      weekday: WEEKDAY_KEYS[utc.getUTCDay()],
      label: date.toLocaleDateString('es-ES', { weekday: 'short' }),
      day: String(date.getDate()),
      month: date.toLocaleDateString('es-ES', { month: 'short' }),
      isToday: index === 0,
    }
  })
}

/**
 * ¿Esa hora de inicio ya ha pasado en la zona del negocio? El backend exige
 * que la hora de inicio sea estrictamente futura.
 */
export function isSlotPastInBusiness(dateValue, slot, timeZone, now = new Date()) {
  const normalized = normalizeSlot(slot)
  if (!dateValue || !normalized) return false
  const today = todayInTimeZone(timeZone, now)
  if (dateValue < today) return true
  if (dateValue > today) return false
  return normalized <= timeInTimeZone(timeZone, now)
}

export function filterFutureSlots(dateValue, slots, timeZone, now = new Date()) {
  const list = Array.isArray(slots) ? slots : []
  return list.filter((slot) => !isSlotPastInBusiness(dateValue, slot, timeZone, now))
}

/**
 * Busca el primer día con huecos a partir de `startDate` (incluido). Salta los
 * días sin turno conocidos para el profesional sin llegar a preguntar.
 */
export async function findFirstAvailableDate({
  startDate,
  today,
  maxDays = 13,
  workingDays = null,
  fetchSlots,
}) {
  let cursor = startDate
  for (let index = 0; index < maxDays; index += 1) {
    if (!cursor) return null
    if (cursor < today) {
      cursor = addDaysToDateValue(cursor, 1)
      continue
    }
    const weekday = weekdayKeyFromDateValue(cursor)
    if (workingDays && workingDays.size > 0 && !workingDays.has(weekday)) {
      cursor = addDaysToDateValue(cursor, 1)
      continue
    }
    const slots = await fetchSlots(cursor)
    if (Array.isArray(slots) && slots.length > 0) {
      return { date: cursor, slots }
    }
    cursor = addDaysToDateValue(cursor, 1)
  }
  return null
}

/**
 * Indica si el profesional tiene turno hoy según sus días laborables.
 * Sin datos de horario no se puede confirmar y devuelve false para no
 * asegurar que hoy se ha quedado sin horas.
 */
export function todayHasWorkingShift(todayValue, workingDays) {
  if (!workingDays || workingDays.size === 0) return false
  const weekday = weekdayKeyFromDateValue(todayValue)
  return Boolean(weekday) && workingDays.has(weekday)
}

export function formatFirstAvailableNotice(
  nextDate,
  firstSlot,
  today,
  todayHasShift = false,
) {
  const tomorrow = addDaysToDateValue(today, 1)
  const dayLabel =
    nextDate === tomorrow ? 'mañana' : `el ${formatDateValueLong(nextDate)}`
  const prefix = todayHasShift
    ? 'Hoy ya no quedan horas.'
    : 'Hoy no hay horas disponibles.'
  return `${prefix} Primer hueco: ${dayLabel} a las ${slotToShortTime(firstSlot)}.`
}
