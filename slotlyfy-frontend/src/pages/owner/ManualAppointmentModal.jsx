import { useEffect, useMemo, useState } from 'react'
import { appointmentApi, businessApi } from '../../api'
import useAsync from '../../hooks/useAsync'
import useBookingAvailability from '../../hooks/useBookingAvailability'
import useEmployeeSchedules from '../../hooks/useEmployeeSchedules'
import { useToast } from '../../hooks/useToast'
import { extractApiError } from '../../lib/errors'
import { isSlotPastInBusiness, timeInTimeZone } from '../../lib/booking'
import { normalizePhone, validatePhone } from '../../lib/phone'
import {
  buildAppointmentDateTime,
  formatDuration,
  formatLongDate,
  normalizeSlot,
  slotToShortTime,
} from '../../lib/format'
import Modal from '../../components/ui/Modal'
import Button from '../../components/ui/Button'
import { Input, Select } from '../../components/ui/FormControls'
import { Alert, LoadingBlock } from '../../components/ui/Feedback'

const FORM_ID = 'manual-appointment-form'

/**
 * Alta manual de una cita por parte del propietario.
 *
 * Siempre crea una cita de invitado (nombre + teléfono obligatorios, email
 * opcional). La cuadrícula muestra los huecos sugeridos por el backend, pero
 * el campo "otra hora" permite cualquier hora múltiplo de 5 minutos: el
 * servidor valida que quepa en un turno y que no solape con citas ni bloqueos.
 */
export default function ManualAppointmentModal({
  open,
  onClose,
  business,
  onCreated,
  initialDate,
  initialEmployeeId,
}) {
  const toast = useToast()

  const [serviceId, setServiceId] = useState('')
  const [employeeId, setEmployeeId] = useState('')
  const [slot, setSlot] = useState('')
  const [customTime, setCustomTime] = useState('')
  const [guestName, setGuestName] = useState('')
  const [guestPhone, setGuestPhone] = useState('')
  const [guestEmail, setGuestEmail] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState(null)
  const [fieldErrors, setFieldErrors] = useState({})

  useEffect(() => {
    if (!open) return
    setServiceId('')
    setEmployeeId(initialEmployeeId ? String(initialEmployeeId) : '')
    setSlot('')
    setCustomTime('')
    setGuestName('')
    setGuestPhone('')
    setGuestEmail('')
    setSubmitting(false)
    setFormError(null)
    setFieldErrors({})
  }, [open, initialDate, initialEmployeeId])

  const services = useAsync(
    () => (business ? businessApi.getBusinessServices(business.id) : Promise.resolve([])),
    [business?.id],
    { immediate: open && Boolean(business) },
  )
  const employees = useAsync(
    () => (business ? businessApi.getBusinessEmployees(business.id) : Promise.resolve([])),
    [business?.id],
    { immediate: open && Boolean(business) },
  )

  const serviceList = useMemo(
    () => (services.data || []).filter((item) => item.active !== false),
    [services.data],
  )
  const employeeList = useMemo(
    () => (employees.data || []).filter((item) => item.active !== false),
    [employees.data],
  )
  const selectedService = useMemo(
    () => serviceList.find((item) => String(item.id) === String(serviceId)),
    [serviceList, serviceId],
  )
  // Solo se ofrecen los profesionales asociados al servicio elegido.
  const offeredEmployeeList = useMemo(() => {
    const ids = Array.isArray(selectedService?.employeeIds)
      ? new Set(selectedService.employeeIds.map(String))
      : null
    return employeeList.filter((item) => !ids || ids.has(String(item.id)))
  }, [employeeList, selectedService])

  useEffect(() => {
    if (!employeeId || !serviceId) return
    if (!offeredEmployeeList.some((item) => String(item.id) === String(employeeId))) {
      setEmployeeId('')
      setSlot('')
      setCustomTime('')
    }
  }, [offeredEmployeeList, employeeId, serviceId])

  const employeeSchedules = useEmployeeSchedules(employeeId, { immediate: open })
  // Sin datos de horario no se atenúa nada: se conserva el comportamiento previo.
  const workingDays = employeeSchedules.hasSchedules ? employeeSchedules.workingDays : null

  const {
    date,
    slots,
    loading: slotsLoading,
    errorMessage: slotsError,
    notice,
    today,
    timeZone,
    dayOptions,
    selectDate,
    clearNotice,
    reload: reloadSlots,
  } = useBookingAvailability({
    open,
    serviceId,
    employeeId,
    timeZone: business?.timeZone,
    workingDays,
    initialDate,
  })

  useEffect(() => {
    setSlot('')
    setCustomTime('')
  }, [date])

  // Si la hora elegida deja de estar disponible (por ejemplo, porque ya ha
  // pasado mientras el modal estaba abierto) se deselecciona.
  useEffect(() => {
    if (!slot || !date || slotsLoading || slotsError) return
    const stillOffered = slots.some((item) => normalizeSlot(item) === normalizeSlot(slot))
    if (!stillOffered) setSlot('')
  }, [slot, date, slots, slotsLoading, slotsError])

  const chosenTime = customTime || slot
  const selectedEmployee = employeeList.find((item) => String(item.id) === String(employeeId))

  const handleSubmit = async (event) => {
    event.preventDefault()

    const errors = {}
    if (!serviceId) errors.serviceId = 'Elige un servicio.'
    if (!employeeId) errors.employeeId = 'Elige un profesional.'
    if (!date) errors.date = 'Elige un día.'
    const normalizedChosen = chosenTime ? normalizeSlot(chosenTime) : null
    if (!chosenTime) {
      errors.time = 'Elige una hora de la cuadrícula o escribe otra.'
    } else if (!normalizedChosen) {
      errors.time = 'Escribe una hora válida.'
    } else if (isSlotPastInBusiness(date, chosenTime, timeZone)) {
      errors.time = 'Esa hora ya ha pasado. Elige una hora futura.'
    } else if (Number(normalizedChosen.split(':')[1]) % 5 !== 0) {
      errors.time = 'Elige una hora en múltiplos de 5 minutos.'
    }
    if (!guestName.trim()) errors.guestName = 'Escribe el nombre del cliente.'
    const guestPhoneError = validatePhone(guestPhone, 'Escribe el teléfono del cliente.')
    if (guestPhoneError) errors.guestPhone = guestPhoneError
    if (guestEmail.trim() && !/^\S+@\S+\.\S+$/.test(guestEmail.trim())) {
      errors.guestEmail = 'El email no tiene un formato válido.'
    }
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors)
      return
    }

    setFieldErrors({})
    setFormError(null)
    setSubmitting(true)
    try {
      const appointment = await appointmentApi.createManualAppointment({
        businessId: business.id,
        employeeId: Number(employeeId),
        serviceId: Number(serviceId),
        appointmentDateTime: buildAppointmentDateTime(date, chosenTime),
        guestName: guestName.trim(),
        guestPhone: normalizePhone(guestPhone),
        guestEmail: guestEmail.trim() || null,
      })
      toast.success(`Cita de ${appointment.clientName} creada y confirmada.`)
      onCreated?.(appointment)
    } catch (error) {
      setFormError(extractApiError(error, 'No hemos podido crear la cita.'))
      // 409: la hora se ocupó o no cabe en el turno. Refrescamos la cuadrícula.
      if (error?.response?.status === 409) reloadSlots()
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      size="lg"
      title="Nueva cita"
      description="Reserva manual para un cliente sin cuenta. Se crea como confirmada."
      footer={
        <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          <Button variant="ghost" onClick={onClose} disabled={submitting}>
            Cancelar
          </Button>
          <Button type="submit" form={FORM_ID} loading={submitting}>
            {submitting ? 'Creando…' : 'Crear cita'}
          </Button>
        </div>
      }
    >
      <form id={FORM_ID} onSubmit={handleSubmit} className="space-y-5" noValidate>
        {formError && (
          <Alert tone="error" title="No hemos podido crear la cita">
            {formError}
          </Alert>
        )}

        {services.errorMessage && <Alert tone="error">{services.errorMessage}</Alert>}
        {employees.errorMessage && <Alert tone="error">{employees.errorMessage}</Alert>}

        <div className="grid gap-4 sm:grid-cols-2">
          <Select
            label="Servicio"
            value={serviceId}
            onChange={(event) => {
              const nextServiceId = event.target.value
              const nextService = serviceList.find(
                (item) => String(item.id) === String(nextServiceId),
              )
              const offeredIds = Array.isArray(nextService?.employeeIds)
                ? new Set(nextService.employeeIds.map(String))
                : null
              if (employeeId && offeredIds && !offeredIds.has(String(employeeId))) {
                setEmployeeId('')
              }
              setServiceId(nextServiceId)
              setSlot('')
              setCustomTime('')
            }}
            placeholder="Selecciona un servicio"
            error={fieldErrors.serviceId}
            required
            disabled={services.loading}
          >
            {serviceList.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name} · {formatDuration(item.duration)}
              </option>
            ))}
          </Select>

          <Select
            label="Profesional"
            value={employeeId}
            onChange={(event) => {
              setEmployeeId(event.target.value)
              setSlot('')
              setCustomTime('')
            }}
            placeholder="Selecciona un profesional"
            error={fieldErrors.employeeId}
            required
            disabled={employees.loading}
          >
            {offeredEmployeeList.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name}
              </option>
            ))}
          </Select>
        </div>

        {services.loading && <LoadingBlock label="Cargando servicios…" />}
        {!services.loading && serviceList.length === 0 && (
          <Alert tone="warning">Este negocio todavía no tiene servicios activos.</Alert>
        )}
        {!employees.loading && employeeList.length === 0 && (
          <Alert tone="warning">Este negocio todavía no tiene profesionales activos.</Alert>
        )}
        {serviceId && employeeList.length > 0 && offeredEmployeeList.length === 0 && (
          <Alert tone="warning">
            Este servicio todavía no tiene profesionales asignados.
          </Alert>
        )}

        <div>
          <p className="mb-2 text-sm font-medium text-slate-700">
            Día <span className="text-rose-500">*</span>
          </p>
          <div
            className="no-scrollbar -mx-1 flex gap-2 overflow-x-auto px-1 pb-1"
            role="group"
            aria-label="Seleccionar día"
          >
            {dayOptions.map((option) => {
              const unavailable = workingDays ? !workingDays.has(option.weekday) : false
              const selected = date === option.value && !unavailable
              return (
                <button
                  key={option.value}
                  type="button"
                  disabled={unavailable}
                  title={unavailable ? 'Sin turno este día' : undefined}
                  onClick={() => {
                    setSlot('')
                    setCustomTime('')
                    selectDate(option.value)
                  }}
                  aria-pressed={selected}
                  className={`flex min-h-16 w-16 shrink-0 flex-col items-center justify-center rounded-xl border py-2 transition ${
                    selected
                      ? 'border-brand-600 bg-brand-600 text-white shadow-sm'
                      : unavailable
                        ? 'cursor-not-allowed border-slate-200 bg-slate-50 text-slate-300'
                        : 'border-slate-200 bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50'
                  }`}
                >
                  <span className="text-[11px] font-medium capitalize opacity-80">
                    {option.label}
                  </span>
                  <span className="text-base font-bold leading-tight">{option.day}</span>
                  <span className="text-[11px] font-medium capitalize opacity-80">
                    {option.month}
                  </span>
                </button>
              )
            })}
          </div>

          {notice && (
            <Alert tone="info" className="mt-3" onDismiss={clearNotice}>
              {notice}
            </Alert>
          )}

          {employeeId && employeeSchedules.loading && (
            <p className="mt-1.5 text-xs text-slate-500">Comprobando turnos…</p>
          )}
          {employeeId && !employeeSchedules.loading && employeeSchedules.errorMessage && (
            <p className="mt-1.5 text-xs text-amber-700">
              No hemos podido comprobar los turnos del profesional; puedes elegir cualquier día.
            </p>
          )}
          {employeeId &&
            !employeeSchedules.loading &&
            !employeeSchedules.errorMessage &&
            !employeeSchedules.hasSchedules && (
              <p className="mt-1.5 text-xs text-amber-700">
                Este profesional todavía no tiene ningún turno configurado. Puedes escribir una
                hora, pero el servidor la rechazará si queda fuera de su horario.
              </p>
            )}
          {workingDays && (
            <p className="mt-1.5 text-xs text-slate-500">
              Los días atenuados no tienen turno para este profesional.
            </p>
          )}

          {fieldErrors.date && (
            <p className="mt-1.5 text-xs font-medium text-rose-600">{fieldErrors.date}</p>
          )}
        </div>

        <div>
          <div className="mb-2 flex items-baseline justify-between gap-3">
            <p className="text-sm font-medium text-slate-700">
              Hora <span className="text-rose-500">*</span>
            </p>
            {selectedService && selectedEmployee && (
              <p className="truncate text-xs text-slate-500">
                {selectedService.name} con {selectedEmployee.name}
              </p>
            )}
          </div>

          {!serviceId || !employeeId || !date ? (
            <p className="rounded-xl border border-dashed border-slate-300 px-4 py-6 text-center text-sm text-slate-500">
              Elige servicio, profesional y día para ver los huecos libres.
            </p>
          ) : slotsLoading ? (
            <LoadingBlock label="Consultando huecos…" />
          ) : slotsError ? (
            <Alert tone="error" title="No hemos podido consultar la disponibilidad">
              {slotsError}
            </Alert>
          ) : (
            <>
              {slots.length > 0 ? (
                <div className="grid grid-cols-3 gap-2 sm:grid-cols-4 md:grid-cols-5">
                  {slots.map((item) => {
                    const active = !customTime && slot === item
                    return (
                      <button
                        key={item}
                        type="button"
                        onClick={() => {
                          setSlot(item)
                          setCustomTime('')
                        }}
                        aria-pressed={active}
                        className={`min-h-11 rounded-xl border px-3 py-2.5 text-sm font-semibold transition ${
                          active
                            ? 'border-brand-600 bg-brand-600 text-white shadow-sm'
                            : 'border-slate-200 bg-white text-slate-800 hover:border-brand-400 hover:bg-brand-50 hover:text-brand-800'
                        }`}
                      >
                        {slotToShortTime(item)}
                      </button>
                    )
                  })}
                </div>
              ) : (
                <p className="rounded-xl border border-dashed border-slate-300 px-4 py-6 text-center text-sm text-slate-500">
                  No hay huecos sugeridos ese día, pero puedes escribir otra hora libre.
                </p>
              )}

              <div className="mt-3">
                <Input
                  label="Otra hora"
                  type="time"
                  step="300"
                  min={date === today ? slotToShortTime(timeInTimeZone(timeZone)) : undefined}
                  value={customTime}
                  onChange={(event) => {
                    setCustomTime(event.target.value)
                    setSlot('')
                  }}
                  hint="Cualquier hora múltiplo de 5 minutos dentro del turno del profesional."
                />
              </div>
            </>
          )}
          {fieldErrors.time && (
            <p className="mt-1.5 text-xs font-medium text-rose-600">{fieldErrors.time}</p>
          )}
        </div>

        {date && chosenTime && (
          <p className="rounded-xl bg-brand-50/70 px-4 py-3 text-sm text-brand-800 ring-1 ring-brand-100">
            {formatLongDate(date)} a las {slotToShortTime(chosenTime)}
          </p>
        )}

        <div className="grid gap-4 sm:grid-cols-2">
          <Input
            label="Nombre del cliente"
            value={guestName}
            onChange={(event) => setGuestName(event.target.value)}
            placeholder="María López"
            error={fieldErrors.guestName}
            autoComplete="name"
            required
          />
          <Input
            label="Teléfono"
            type="tel"
            inputMode="tel"
            value={guestPhone}
            onChange={(event) => setGuestPhone(event.target.value)}
            placeholder="600 123 456"
            error={fieldErrors.guestPhone}
            autoComplete="tel"
            required
          />
        </div>

        <Input
          label="Email (opcional)"
          type="email"
          value={guestEmail}
          onChange={(event) => setGuestEmail(event.target.value)}
          placeholder="maria@example.com"
          hint="Si lo indicas, se envía la confirmación de la cita."
          error={fieldErrors.guestEmail}
          autoComplete="email"
        />
      </form>
    </Modal>
  )
}
