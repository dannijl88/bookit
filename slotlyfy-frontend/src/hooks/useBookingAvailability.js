import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { appointmentApi } from '../api'
import { extractApiError } from '../lib/errors'
import {
  addDaysToDateValue,
  buildDayOptions,
  filterFutureSlots,
  findFirstAvailableDate,
  formatFirstAvailableNotice,
  normalizeTimeZone,
  todayHasWorkingShift,
  weekdayKeyFromDateValue,
} from '../lib/booking'
import useBusinessClock from './useBusinessClock'

const DEFAULT_DAYS = 14
const PAST_DATE_NOTICE =
  'La fecha elegida ya había pasado. Te mostramos la disponibilidad desde hoy.'
const NEW_DAY_NOTICE = 'Ha cambiado el día. Te mostramos la disponibilidad de hoy.'
const NO_SHIFT_ANY_DAY_NOTICE =
  'Hoy no hay horas disponibles y no hemos encontrado huecos en los próximos días.'
const NO_SLOTS_ANY_DAY_NOTICE =
  'Hoy ya no quedan horas y no hemos encontrado huecos en los próximos días.'
const NO_WORKING_DAY_NOTICE =
  'Ese día no tiene turno para este profesional. Te mostramos la disponibilidad desde hoy.'

/**
 * Lógica compartida por "Nueva cita" (panel) y la reserva del cliente:
 * - "Hoy" y el filtrado de horas pasadas usan la zona del negocio.
 * - El día por defecto es hoy (o `initialDate` si es una fecha futura válida).
 * - Si hoy no quedan huecos, busca el primer día con disponibilidad y avisa.
 * - Nunca expone fechas anteriores a hoy en la tira de días.
 */
export default function useBookingAvailability({
  open,
  serviceId,
  employeeId,
  timeZone,
  workingDays = null,
  initialDate = null,
  daysOffered = DEFAULT_DAYS,
}) {
  const zone = normalizeTimeZone(timeZone)
  const { now, today } = useBusinessClock(zone, { enabled: open })
  const dayOptions = useMemo(() => buildDayOptions(today, daysOffered), [today, daysOffered])
  const lastDay = useMemo(() => addDaysToDateValue(today, daysOffered - 1), [today, daysOffered])

  const [date, setDate] = useState('')
  const [rawSlots, setRawSlots] = useState(null)
  const [fetching, setFetching] = useState(false)
  const [jumping, setJumping] = useState(false)
  const [errorMessage, setErrorMessage] = useState(null)
  const [notice, setNotice] = useState(null)
  const [refreshTick, setRefreshTick] = useState(0)

  const requestIdRef = useRef(0)
  const autoJumpKeyRef = useRef(null)
  const autoJumpRunningRef = useRef(false)
  const previousTodayRef = useRef(today)
  const initializedRef = useRef(false)

  // Reinicio al abrir, reubicación de fechas pasadas y cambio de día.
  useEffect(() => {
    if (!open) {
      requestIdRef.current += 1
      initializedRef.current = false
      autoJumpRunningRef.current = false
      autoJumpKeyRef.current = null
      previousTodayRef.current = today
      setDate('')
      setRawSlots(null)
      setFetching(false)
      setJumping(false)
      setErrorMessage(null)
      setNotice(null)
      return
    }

    const todayChanged = initializedRef.current && previousTodayRef.current !== today
    previousTodayRef.current = today
    initializedRef.current = true

    let start = today
    let nextNotice = null
    if (!todayChanged && initialDate && initialDate >= today && initialDate <= lastDay) {
      start = initialDate
    } else if (initialDate && initialDate < today) {
      nextNotice = PAST_DATE_NOTICE
    }
    if (todayChanged) nextNotice = NEW_DAY_NOTICE

    autoJumpKeyRef.current = null
    autoJumpRunningRef.current = false
    setDate(start)
    setRawSlots(null)
    setErrorMessage(null)
    setNotice(nextNotice)
  }, [open, initialDate, today, lastDay])

  // Carga de huecos del día seleccionado.
  useEffect(() => {
    if (!open || !serviceId || !employeeId || !date) {
      requestIdRef.current += 1
      setRawSlots(null)
      setFetching(false)
      return
    }

    const requestId = requestIdRef.current + 1
    requestIdRef.current = requestId
    setFetching(true)
    setErrorMessage(null)
    setRawSlots(null)

    appointmentApi
      .getAvailability({ employeeId, serviceOfferingId: serviceId, date })
      .then((data) => {
        if (requestIdRef.current !== requestId) return
        setRawSlots(Array.isArray(data) ? data : [])
      })
      .catch((error) => {
        if (requestIdRef.current !== requestId) return
        setErrorMessage(
          extractApiError(
            error,
            'No hemos podido consultar la disponibilidad. Inténtalo de nuevo.',
          ),
        )
        setRawSlots([])
      })
      .finally(() => {
        if (requestIdRef.current === requestId) setFetching(false)
      })
  }, [open, serviceId, employeeId, date, refreshTick])

  // Si el profesional no trabaja el día elegido (por ejemplo al cambiar de
  // profesional), volvemos a hoy en lugar de dejar una fecha imposible.
  useEffect(() => {
    if (!open || !date || !workingDays || workingDays.size === 0) return
    if (date < today) {
      setDate(today)
      return
    }
    if (date > today && !workingDays.has(weekdayKeyFromDateValue(date))) {
      autoJumpKeyRef.current = null
      setNotice(NO_WORKING_DAY_NOTICE)
      setDate(today)
    }
  }, [open, date, today, workingDays])

  const slots = useMemo(() => {
    if (!date || rawSlots == null) return []
    return filterFutureSlots(date, rawSlots, zone, now)
  }, [date, rawSlots, zone, now])

  const hasSelection = Boolean(open && serviceId && employeeId && date)
  const hasSlots = slots.length > 0
  const autoJumpKey = `${serviceId}:${employeeId}:${today}`

  // Si hoy se queda sin huecos, salta al primer día con disponibilidad.
  useEffect(() => {
    if (!hasSelection || date !== today) return undefined
    if (fetching || errorMessage || rawSlots == null || hasSlots) return undefined
    if (autoJumpKeyRef.current === autoJumpKey || autoJumpRunningRef.current) {
      return undefined
    }

    autoJumpKeyRef.current = autoJumpKey
    autoJumpRunningRef.current = true
    const todayHasShift = todayHasWorkingShift(today, workingDays)
    let cancelled = false
    setJumping(true)

    const search = async () => {
      try {
        const result = await findFirstAvailableDate({
          startDate: addDaysToDateValue(today, 1),
          today,
          maxDays: daysOffered - 1,
          workingDays,
          fetchSlots: (candidateDate) =>
            appointmentApi.getAvailability({
              employeeId,
              serviceOfferingId: serviceId,
              date: candidateDate,
            }),
        })
        if (cancelled) return
        if (result) {
          setDate(result.date)
          setNotice(
            formatFirstAvailableNotice(
              result.date,
              result.slots[0],
              today,
              todayHasShift,
            ),
          )
        } else {
          setNotice(todayHasShift ? NO_SLOTS_ANY_DAY_NOTICE : NO_SHIFT_ANY_DAY_NOTICE)
        }
      } catch (error) {
        if (cancelled) return
        autoJumpKeyRef.current = null
        setErrorMessage(
          extractApiError(
            error,
            'No hemos podido buscar el siguiente hueco. Inténtalo de nuevo.',
          ),
        )
      } finally {
        if (!cancelled) {
          autoJumpRunningRef.current = false
          setJumping(false)
        }
      }
    }
    search()

    return () => {
      cancelled = true
      autoJumpRunningRef.current = false
    }
  }, [
    hasSelection,
    date,
    today,
    fetching,
    errorMessage,
    rawSlots,
    hasSlots,
    autoJumpKey,
    employeeId,
    serviceId,
    workingDays,
    daysOffered,
  ])

  const selectDate = useCallback(
    (value) => {
      if (!value) return
      let next = value
      if (next < today) next = today
      if (next > lastDay) next = lastDay
      if (next === today) autoJumpKeyRef.current = null
      setNotice(null)
      setDate(next)
      if (next === date) setRefreshTick((tick) => tick + 1)
    },
    [date, lastDay, today],
  )

  const clearNotice = useCallback(() => setNotice(null), [])
  const reload = useCallback(() => setRefreshTick((tick) => tick + 1), [])

  return {
    date,
    slots,
    loading: Boolean(open && serviceId && employeeId && date && (fetching || jumping)),
    fetching: Boolean(open && serviceId && employeeId && date && fetching),
    jumping,
    errorMessage,
    notice,
    today,
    now,
    timeZone: zone,
    dayOptions,
    selectDate,
    clearNotice,
    reload,
  }
}
