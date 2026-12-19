import { useMemo, useState } from 'react'
import { CalendarDays, ChevronLeft, ChevronRight } from 'lucide-react'
import { appointmentApi, businessApi } from '../../api'
import useAsync from '../../hooks/useAsync'
import { useToast } from '../../hooks/useToast'
import { extractApiError } from '../../lib/errors'
import { formatPhoneDisplay, normalizePhone, phoneHref } from '../../lib/phone'
import { resolveListState } from '../../lib/viewState'
import {
  addDays,
  formatDate,
  formatDuration,
  formatLongDate,
  formatTime,
  parseLocalDateTime,
  startOfToday,
  toDateInputValue,
} from '../../lib/format'
import { Card, StatusBadge } from '../../components/ui/Card'
import Button from '../../components/ui/Button'
import Modal from '../../components/ui/Modal'
import { Alert, EmptyState, LoadingBlock } from '../../components/ui/Feedback'
import EmptyBusinessState from './EmptyBusinessState'
import ManualAppointmentModal from './ManualAppointmentModal'
import { useOwner } from './OwnerContext'

/**
 * Acciones que el backend permite en cada estado. La cancelación pide
 * confirmación en un modal del proyecto (nunca window.confirm).
 */
const TRANSITIONS = {
  PENDING: [
    { status: 'CONFIRMED', label: 'Confirmar', variant: 'primary' },
    { status: 'CANCELLED', label: 'Cancelar', variant: 'danger-ghost' },
  ],
  CONFIRMED: [
    { status: 'COMPLETED', label: 'Completar', variant: 'primary' },
    { status: 'CANCELLED', label: 'Cancelar', variant: 'danger-ghost' },
  ],
  COMPLETED: [],
  CANCELLED: [],
}

const STATUS_LABELS = {
  CONFIRMED: 'confirmada',
  COMPLETED: 'completada',
  CANCELLED: 'cancelada',
  PENDING: 'pendiente',
}

/** Lunes de la semana de `date` (la agenda semanal empieza en lunes). */
function startOfWeek(date) {
  const offset = (date.getDay() + 6) % 7
  return addDays(date, -offset)
}

function endTime(start, duration) {
  const parsed = parseLocalDateTime(start)
  const minutes = Number(duration)
  if (!parsed || !Number.isFinite(minutes) || minutes <= 0) return null
  const end = new Date(parsed.getTime() + minutes * 60000)
  return end.toLocaleTimeString('es-ES', { hour: '2-digit', minute: '2-digit' })
}

/**
 * wa.me exige el número en formato internacional sin signos. El backend ya
 * quita espacios, guiones y +34; aquí añadimos el 34 si falta.
 */
function whatsappUrl(phone) {
  const normalized = normalizePhone(phone)
  const digits = String(normalized || phone || '').replace(/\D/g, '')
  if (!digits) return null
  return `https://wa.me/${
    normalized ? digits : digits.length === 9 ? `34${digits}` : digits
  }`
}

/** `YYYY-MM-DD` a texto largo sin depender de la zona del navegador. */
function dayLabel(day) {
  return formatLongDate(`${day}T00:00:00`)
}

export default function OwnerAgendaPage() {
  const { business } = useOwner()
  const toast = useToast()

  const [anchor, setAnchor] = useState(() => startOfToday())
  const [view, setView] = useState('day')
  const [employeeFilter, setEmployeeFilter] = useState('')
  const [selected, setSelected] = useState(null)
  const [cancelTarget, setCancelTarget] = useState(null)
  const [busy, setBusy] = useState(false)
  const [manualOpen, setManualOpen] = useState(false)

  const employees = useAsync(
    () => (business ? businessApi.getBusinessEmployees(business.id) : Promise.resolve([])),
    [business?.id],
    { immediate: Boolean(business) },
  )

  const range = useMemo(() => {
    if (view === 'day') {
      const day = toDateInputValue(anchor)
      return { from: day, to: day }
    }
    const monday = startOfWeek(anchor)
    return { from: toDateInputValue(monday), to: toDateInputValue(addDays(monday, 6)) }
  }, [anchor, view])

  const agenda = useAsync(
    () =>
      business
        ? businessApi.getBusinessAgenda({
            businessId: business.id,
            from: range.from,
            to: range.to,
            employeeId: employeeFilter || undefined,
          })
        : Promise.resolve(null),
    [business?.id, range.from, range.to, employeeFilter],
    { immediate: Boolean(business) },
  )

  const employeeList = useMemo(
    () => (employees.data || []).filter((item) => item.active !== false),
    [employees.data],
  )

  const appointments = agenda.data?.appointments || []
  const timeOffs = agenda.data?.timeOffs || []

  /** Citas y bloqueos en una sola línea temporal ordenada por hora de inicio. */
  const entries = useMemo(() => {
    const items = [
      ...appointments.map((appointment) => ({
        kind: 'appointment',
        start: appointment.appointmentDateTime,
        appointment,
      })),
      ...timeOffs.map((timeOff) => ({
        kind: 'timeOff',
        start: timeOff.startDatetime,
        timeOff,
      })),
    ]
    return items.sort((a, b) => String(a.start).localeCompare(String(b.start)))
  }, [appointments, timeOffs])

  const weekDays = useMemo(() => {
    if (view !== 'week') return []
    const monday = startOfWeek(anchor)
    return Array.from({ length: 7 }, (_, index) => toDateInputValue(addDays(monday, index)))
  }, [anchor, view])

  if (!business) return <EmptyBusinessState />

  const listState = resolveListState({
    loading: agenda.loading,
    error: Boolean(agenda.errorMessage),
    count: entries.length,
  })

  const move = (amount) => setAnchor((current) => addDays(current, amount))
  const goToday = () => setAnchor(startOfToday())

  const changeStatus = async (appointment, status) => {
    setBusy(true)
    try {
      await appointmentApi.updateAppointmentStatus(appointment.id, status)
      toast.success(`Cita marcada como ${STATUS_LABELS[status] || status.toLowerCase()}.`)
      setSelected(null)
      setCancelTarget(null)
      agenda.reload()
    } catch (error) {
      toast.error(extractApiError(error, 'No hemos podido cambiar el estado de la cita.'))
    } finally {
      setBusy(false)
    }
  }

  const requestCancel = (appointment) => {
    setSelected(null)
    setCancelTarget(appointment)
  }

  const rangeLabel =
    view === 'day'
      ? dayLabel(range.from)
      : `${formatDate(`${range.from}T00:00:00`)} – ${formatDate(`${range.to}T00:00:00`)}`

  const actions = selected ? TRANSITIONS[selected.status] || [] : []

  const renderEntry = (entry) => {
    if (entry.kind === 'timeOff') {
      const { timeOff } = entry
      return (
        <Card key={`timeoff-${timeOff.id}`} className="border-amber-200 bg-amber-50/70 p-4">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="min-w-0">
              <p className="text-sm font-bold text-amber-900">
                {formatTime(timeOff.startDatetime)} – {formatTime(timeOff.endDatetime)}
              </p>
              <p className="mt-1 text-sm text-amber-800">
                Bloqueo · {timeOff.reason || 'Sin motivo indicado'}
              </p>
              <p className="mt-0.5 text-xs text-amber-700">{timeOff.employeeName}</p>
            </div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-100 px-2.5 py-1 text-xs font-semibold text-amber-800 ring-1 ring-amber-600/20 ring-inset">
              <span className="h-1.5 w-1.5 rounded-full bg-amber-500" aria-hidden="true" />
              Bloqueo
            </span>
          </div>
        </Card>
      )
    }

    const { appointment } = entry
    const call = appointment.clientPhone
    const whatsapp = whatsappUrl(appointment.clientPhone)
    const finish = endTime(appointment.appointmentDateTime, appointment.serviceOfferingDuration)

    return (
      <Card key={`appointment-${appointment.id}`} className="p-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <button
            type="button"
            onClick={() => setSelected(appointment)}
            className="min-w-0 flex-1 text-left"
          >
            <p className="text-sm font-bold text-slate-900">
              {formatTime(appointment.appointmentDateTime)}
              {finish ? ` – ${finish}` : ''}
            </p>
            <p className="mt-1 text-sm font-medium text-slate-800">
              {appointment.clientName} · {appointment.serviceOfferingName}
            </p>
            <p className="mt-0.5 text-xs text-slate-500">
              {formatDuration(appointment.serviceOfferingDuration)} · con {appointment.employeeName}
            </p>
          </button>
          <StatusBadge status={appointment.status} />
        </div>

        {(call || whatsapp) && (
          <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3">
            {call && (
              <a
                href={`tel:${phoneHref(call)}`}
                className="inline-flex min-h-9 items-center rounded-lg px-2.5 text-sm font-semibold text-brand-700 transition hover:bg-brand-50"
              >
                {formatPhoneDisplay(call)}
              </a>
            )}
            {whatsapp && (
              <a
                href={whatsapp}
                target="_blank"
                rel="noreferrer"
                className="inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-emerald-50 px-2.5 text-sm font-semibold text-emerald-700 transition hover:bg-emerald-100"
              >
                WhatsApp
              </a>
            )}
          </div>
        )}
      </Card>
    )
  }

  return (
    <div>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold tracking-tight text-slate-900">Agenda</h2>
          <p className="mt-1 text-sm text-slate-500">
            Citas y bloqueos del equipo, día a día o por semana.
          </p>
        </div>
        <Button onClick={() => setManualOpen(true)}>Nueva cita</Button>
      </div>

      <Card className="mt-4 p-3 sm:p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-2">
            <Button
              variant="secondary"
              size="sm"
              onClick={() => move(view === 'day' ? -1 : -7)}
              aria-label={view === 'day' ? 'Día anterior' : 'Semana anterior'}
            >
              <ChevronLeft className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            </Button>
            <Button variant="secondary" size="sm" onClick={goToday}>
              Hoy
            </Button>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => move(view === 'day' ? 1 : 7)}
              aria-label={view === 'day' ? 'Día siguiente' : 'Semana siguiente'}
            >
              <ChevronRight className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
            </Button>
          </div>

          <div className="flex rounded-xl bg-slate-100 p-1" role="group" aria-label="Vista de agenda">
            {[
              { value: 'day', label: 'Día' },
              { value: 'week', label: 'Semana' },
            ].map((option) => (
              <button
                key={option.value}
                type="button"
                onClick={() => setView(option.value)}
                aria-pressed={view === option.value}
                className={`flex-1 rounded-lg px-4 py-1.5 text-sm font-semibold transition sm:flex-none ${
                  view === option.value
                    ? 'bg-white text-slate-900 shadow-sm'
                    : 'text-slate-500 hover:text-slate-700'
                }`}
              >
                {option.label}
              </button>
            ))}
          </div>
        </div>

        <p className="mt-3 text-sm font-semibold text-slate-700 first-letter:uppercase">
          {rangeLabel}
        </p>
      </Card>

      <div className="no-scrollbar -mx-4 mt-4 mb-5 overflow-x-auto px-4 sm:mx-0 sm:px-0">
        <div className="flex min-w-max gap-2" role="group" aria-label="Filtrar por empleado">
          <Chip
            active={!employeeFilter}
            label="Todos"
            onClick={() => setEmployeeFilter('')}
          />
          {employeeList.map((employee) => (
            <Chip
              key={employee.id}
              active={String(employeeFilter) === String(employee.id)}
              label={employee.name}
              onClick={() => setEmployeeFilter(employee.id)}
            />
          ))}
        </div>
      </div>

      {employees.errorMessage && (
        <Alert tone="error" className="mb-4">
          {employees.errorMessage}
        </Alert>
      )}

      {agenda.errorMessage && (
        <Alert tone="error" className="mb-4" title="No hemos podido cargar la agenda">
          {agenda.errorMessage}
        </Alert>
      )}

      {listState === 'loading' && <LoadingBlock label="Cargando agenda…" />}

      {listState === 'empty' && (
        <EmptyState
          icon={CalendarDays}
          title={employeeFilter ? 'Sin actividad para este profesional' : 'Sin citas ni bloqueos'}
          description="Prueba con otro día, cambia de semana o crea una cita manual."
          action={
            <Button variant="secondary" onClick={goToday}>
              Volver a hoy
            </Button>
          }
        />
      )}

      {listState === 'data' && view === 'day' && (
        <div className="space-y-3">{entries.map(renderEntry)}</div>
      )}

      {listState === 'data' && view === 'week' && (
        <div className="space-y-5">
          {weekDays.map((day) => {
            const dayEntries = entries.filter(
              (entry) => String(entry.start).slice(0, 10) === day,
            )
            return (
              <section key={day}>
                <h3 className="mb-2 text-sm font-bold text-slate-800 first-letter:uppercase">
                  {dayLabel(day)}
                </h3>
                {dayEntries.length > 0 ? (
                  <div className="space-y-3">{dayEntries.map(renderEntry)}</div>
                ) : (
                  <p className="rounded-xl border border-dashed border-slate-300 px-4 py-3 text-sm text-slate-500">
                    Sin citas ni bloqueos.
                  </p>
                )}
              </section>
            )
          })}
        </div>
      )}

      <Modal
        open={Boolean(selected)}
        onClose={() => setSelected(null)}
        title={
          selected
            ? `${formatTime(selected.appointmentDateTime)} · ${selected.clientName}`
            : 'Cita'
        }
        description={selected ? formatLongDate(selected.appointmentDateTime) : undefined}
        footer={
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:flex-wrap sm:justify-end">
            <Button variant="ghost" onClick={() => setSelected(null)} disabled={busy}>
              Cerrar
            </Button>
            {actions.map((action) => (
              <Button
                key={action.status}
                variant={action.variant}
                loading={busy}
                onClick={() =>
                  action.status === 'CANCELLED'
                    ? requestCancel(selected)
                    : changeStatus(selected, action.status)
                }
              >
                {action.label}
              </Button>
            ))}
          </div>
        }
      >
        {selected && (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <StatusBadge status={selected.status} />
              <span className="text-sm text-slate-600">
                {selected.serviceOfferingName} ·{' '}
                {formatDuration(selected.serviceOfferingDuration)}
              </span>
            </div>

            <dl className="grid gap-3 text-sm sm:grid-cols-2">
              <Detail label="Profesional" value={selected.employeeName} />
              <Detail
                label="Hora"
                value={`${formatTime(selected.appointmentDateTime)}${
                  endTime(selected.appointmentDateTime, selected.serviceOfferingDuration)
                    ? ` – ${endTime(selected.appointmentDateTime, selected.serviceOfferingDuration)}`
                    : ''
                }`}
              />
              <Detail label="Nombre" value={selected.clientName} />
              <Detail label="Teléfono" value={formatPhoneDisplay(selected.clientPhone) || 'Sin teléfono'} />
              {selected.clientEmail && (
                <Detail label="Email" value={selected.clientEmail} className="sm:col-span-2" />
              )}
            </dl>

            {(selected.clientPhone || whatsappUrl(selected.clientPhone)) && (
              <div className="flex flex-wrap gap-2">
                {selected.clientPhone && (
                  <a
                    href={`tel:${phoneHref(selected.clientPhone)}`}
                    className="inline-flex min-h-10 items-center rounded-xl bg-brand-50 px-3.5 text-sm font-semibold text-brand-700 transition hover:bg-brand-100"
                  >
                    Llamar
                  </a>
                )}
                {whatsappUrl(selected.clientPhone) && (
                  <a
                    href={whatsappUrl(selected.clientPhone)}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex min-h-10 items-center rounded-xl bg-emerald-50 px-3.5 text-sm font-semibold text-emerald-700 transition hover:bg-emerald-100"
                  >
                    Abrir WhatsApp
                  </a>
                )}
              </div>
            )}

            {actions.length === 0 && (
              <p className="text-xs text-slate-500">
                Esta cita ya no admite más cambios de estado.
              </p>
            )}
          </div>
        )}
      </Modal>

      <Modal
        open={Boolean(cancelTarget)}
        onClose={() => {
          if (!busy) setCancelTarget(null)
        }}
        size="sm"
        title="Cancelar cita"
        description={
          cancelTarget
            ? `${cancelTarget.clientName} · ${formatTime(cancelTarget.appointmentDateTime)} · ${formatLongDate(
                cancelTarget.appointmentDateTime,
              )}`
            : undefined
        }
        footer={
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={() => setCancelTarget(null)} disabled={busy}>
              Volver
            </Button>
            <Button
              variant="danger"
              loading={busy}
              onClick={() => changeStatus(cancelTarget, 'CANCELLED')}
            >
              Sí, cancelar
            </Button>
          </div>
        }
      >
        <p className="text-sm text-slate-600">
          La cita pasará a cancelada y se liberará su hueco. Si el cliente o el invitado tienen
          email, se le enviará el aviso de cancelación.
        </p>
      </Modal>

      <ManualAppointmentModal
        open={manualOpen}
        onClose={() => setManualOpen(false)}
        business={business}
        initialDate={view === 'day' ? toDateInputValue(anchor) : range.from}
        initialEmployeeId={employeeFilter || null}
        onCreated={() => {
          setManualOpen(false)
          agenda.reload()
        }}
      />
    </div>
  )
}

function Chip({ active, label, onClick }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      className={`inline-flex min-h-10 items-center rounded-full border px-4 text-sm font-semibold transition ${
        active
          ? 'border-brand-600 bg-brand-600 text-white shadow-sm'
          : 'border-slate-200 bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50'
      }`}
    >
      {label}
    </button>
  )
}

function Detail({ label, value, className = '' }) {
  return (
    <div className={className}>
      <dt className="text-xs font-semibold tracking-wide text-slate-500 uppercase">{label}</dt>
      <dd className="mt-0.5 font-medium text-slate-800">{value}</dd>
    </div>
  )
}
