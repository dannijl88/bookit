import { useMemo, useState } from 'react'
import { Palmtree } from 'lucide-react'
import { appointmentApi, businessApi, ownerApi } from '../../api'
import useAsync from '../../hooks/useAsync'
import { useToast } from '../../hooks/useToast'
import { extractApiError } from '../../lib/errors'
import { formatPhoneDisplay } from '../../lib/phone'
import { resolveListState } from '../../lib/viewState'
import {
  addDays,
  formatDate,
  formatDateTime,
  formatTime,
  parseLocalDateTime,
  startOfToday,
  toDateInputValue,
} from '../../lib/format'
import { Card, StatusBadge } from '../../components/ui/Card'
import Button from '../../components/ui/Button'
import { Input, Select, Textarea } from '../../components/ui/FormControls'
import { Alert, EmptyState, LoadingBlock } from '../../components/ui/Feedback'
import Modal from '../../components/ui/Modal'
import EmptyBusinessState from './EmptyBusinessState'
import { useOwner } from './OwnerContext'

const MODES = [
  { value: 'day', label: 'Día completo' },
  { value: 'range', label: 'Varios días' },
  { value: 'hours', label: 'Horas sueltas' },
]

const EMPTY_ERRORS = {}

function atMidnight(dateValue) {
  return `${dateValue}T00:00:00`
}

function nextDateValue(dateValue) {
  const date = new Date(`${dateValue}T00:00:00`)
  return toDateInputValue(addDays(date, 1))
}

function atTime(dateValue, timeValue) {
  return `${dateValue}T${timeValue}:00`
}

/** Texto legible para un bloqueo (día completo, varios días u horas). */
function blockLabel(block) {
  const start = parseLocalDateTime(block.startDatetime)
  const end = parseLocalDateTime(block.endDatetime)
  if (!start || !end) return '—'

  const fullDays = start.getHours() === 0 && start.getMinutes() === 0
    && end.getHours() === 0 && end.getMinutes() === 0

  if (fullDays) {
    const lastIncluded = new Date(end.getTime() - 1)
    if (lastIncluded.toDateString() === start.toDateString()) {
      return `Día completo · ${formatDate(block.startDatetime)}`
    }
    return `${formatDate(block.startDatetime)} → ${formatDate(
      `${toDateInputValue(lastIncluded)}T00:00:00`,
    )}`
  }

  return `${formatDate(block.startDatetime)} · ${formatTime(block.startDatetime)}–${formatTime(
    block.endDatetime,
  )}`
}

export default function OwnerTimeOffPage() {
  const { business } = useOwner()
  const toast = useToast()

  const [employeeId, setEmployeeId] = useState('')
  const [mode, setMode] = useState('day')
  const [dayDate, setDayDate] = useState(() => toDateInputValue(addDays(startOfToday(), 1)))
  const [rangeStart, setRangeStart] = useState(() => toDateInputValue(addDays(startOfToday(), 1)))
  const [rangeEnd, setRangeEnd] = useState(() => toDateInputValue(addDays(startOfToday(), 1)))
  const [hoursDate, setHoursDate] = useState(() => toDateInputValue(addDays(startOfToday(), 1)))
  const [startTime, setStartTime] = useState('09:00')
  const [endTime, setEndTime] = useState('10:00')
  const [reason, setReason] = useState('')
  const [errors, setErrors] = useState(EMPTY_ERRORS)
  const [formError, setFormError] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  const [conflicts, setConflicts] = useState([])
  const [conflictsOpen, setConflictsOpen] = useState(false)
  const [cancelTarget, setCancelTarget] = useState(null)
  const [busyCancel, setBusyCancel] = useState(false)

  const [deleteTarget, setDeleteTarget] = useState(null)
  const [busyDelete, setBusyDelete] = useState(false)

  const employees = useAsync(
    () => (business ? businessApi.getBusinessEmployees(business.id) : Promise.resolve([])),
    [business?.id],
    { immediate: Boolean(business) },
  )

  const employeeList = useMemo(
    () => (employees.data || []).filter((item) => item.active !== false),
    [employees.data],
  )
  const activeEmployeeId = employeeId || employeeList[0]?.id || ''

  const timeOffs = useAsync(
    () =>
      activeEmployeeId
        ? ownerApi.getEmployeeTimeOffs(activeEmployeeId)
        : Promise.resolve([]),
    [activeEmployeeId],
    { immediate: Boolean(activeEmployeeId) },
  )

  const blocks = useMemo(
    () =>
      (timeOffs.data || [])
        .slice()
        .sort((a, b) => String(b.startDatetime).localeCompare(String(a.startDatetime))),
    [timeOffs.data],
  )

  if (!business) return <EmptyBusinessState />

  const listState = resolveListState({
    loading: timeOffs.loading,
    error: Boolean(timeOffs.errorMessage),
    count: blocks.length,
  })

  const validate = () => {
    const next = {}
    if (!activeEmployeeId) next.employeeId = 'Elige un profesional.'

    if (mode === 'range') {
      if (!rangeStart) next.rangeStart = 'Indica el primer día.'
      if (!rangeEnd) next.rangeEnd = 'Indica el último día.'
      else if (rangeStart && rangeEnd < rangeStart) {
        next.rangeEnd = 'El último día no puede ser anterior al primero.'
      }
    }
    if (mode === 'hours') {
      if (!hoursDate) next.hoursDate = 'Elige el día.'
      if (!startTime) next.startTime = 'Indica la hora de inicio.'
      if (!endTime) next.endTime = 'Indica la hora de fin.'
      else if (startTime && endTime <= startTime) {
        next.endTime = 'La hora de fin debe ser posterior a la de inicio.'
      }
    }

    setErrors(next)
    return Object.keys(next).length === 0
  }

  const buildRange = () => {
    if (mode === 'day') {
      return { startDatetime: atMidnight(dayDate), endDatetime: atMidnight(nextDateValue(dayDate)) }
    }
    if (mode === 'range') {
      return {
        startDatetime: atMidnight(rangeStart),
        endDatetime: atMidnight(nextDateValue(rangeEnd)),
      }
    }
    return {
      startDatetime: atTime(hoursDate, startTime),
      endDatetime: atTime(hoursDate, endTime),
    }
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    setFormError(null)
    if (!validate()) return

    const { startDatetime, endDatetime } = buildRange()
    setSubmitting(true)
    try {
      const result = await ownerApi.createTimeOff({
        employeeId: activeEmployeeId,
        startDatetime,
        endDatetime,
        reason: reason.trim() || null,
      })
      setReason('')
      timeOffs.reload()
      if (result.conflicts.length > 0) {
        setConflicts(result.conflicts)
        setConflictsOpen(true)
        toast.info(
          `Bloqueo creado. Hay ${result.conflicts.length} cita(s) activa(s) dentro del rango; no se ha cancelado ninguna.`,
        )
      } else {
        toast.success('Bloqueo creado sin citas afectadas.')
      }
    } catch (error) {
      setFormError(extractApiError(error, 'No hemos podido crear el bloqueo.'))
    } finally {
      setSubmitting(false)
    }
  }

  const cancelConflict = async (appointment) => {
    setBusyCancel(true)
    try {
      await appointmentApi.updateAppointmentStatus(appointment.id, 'CANCELLED')
      setConflicts((current) => current.filter((item) => item.id !== appointment.id))
      setCancelTarget(null)
      toast.success('Cita cancelada. Si tenía email, se ha enviado el aviso.')
    } catch (error) {
      toast.error(extractApiError(error, 'No hemos podido cancelar la cita.'))
    } finally {
      setBusyCancel(false)
    }
  }

  const confirmDelete = async () => {
    setBusyDelete(true)
    try {
      await ownerApi.deleteTimeOff(deleteTarget.id)
      setDeleteTarget(null)
      toast.success('Bloqueo eliminado. La disponibilidad vuelve a estar abierta.')
      timeOffs.reload()
    } catch (error) {
      toast.error(extractApiError(error, 'No hemos podido eliminar el bloqueo.'))
    } finally {
      setBusyDelete(false)
    }
  }

  return (
    <div>
      <div>
        <h2 className="text-lg font-bold tracking-tight text-slate-900">Bloqueos</h2>
        <p className="mt-1 text-sm text-slate-500">
          Bloquea días u horas de un profesional. Al crearlo te avisaremos de las citas que ya
          existan dentro del rango; no se cancela ninguna automáticamente.
        </p>
      </div>

      <Card className="mt-4 p-4 sm:p-5">
        <h3 className="text-sm font-bold text-slate-900">Nuevo bloqueo</h3>

        {employees.errorMessage && (
          <Alert tone="error" className="mt-3">
            {employees.errorMessage}
          </Alert>
        )}

        {employees.loading ? (
          <LoadingBlock label="Cargando profesionales…" className="mt-3" />
        ) : employeeList.length === 0 ? (
          <Alert tone="warning" className="mt-3">
            Todavía no tienes profesionales activos. Añade uno en la pestaña Equipo.
          </Alert>
        ) : (
          <form onSubmit={handleSubmit} className="mt-3 space-y-4" noValidate>
            {formError && (
              <Alert tone="error" title="No hemos podido crear el bloqueo">
                {formError}
              </Alert>
            )}

            <Select
              label="Profesional"
              value={activeEmployeeId}
              onChange={(event) => {
                setEmployeeId(event.target.value)
                setErrors((current) => ({ ...current, employeeId: undefined }))
              }}
              error={errors.employeeId}
              required
            >
              {employeeList.map((employee) => (
                <option key={employee.id} value={employee.id}>
                  {employee.name}
                </option>
              ))}
            </Select>

            <div>
              <p className="mb-1.5 text-sm font-medium text-slate-700">Tipo de bloqueo</p>
              <div className="grid grid-cols-3 gap-1 rounded-xl bg-slate-100 p-1">
                {MODES.map((option) => (
                  <button
                    key={option.value}
                    type="button"
                    onClick={() => {
                      setMode(option.value)
                      setErrors(EMPTY_ERRORS)
                    }}
                    aria-pressed={mode === option.value}
                    className={`rounded-lg px-2 py-2 text-xs font-semibold transition sm:text-sm ${
                      mode === option.value
                        ? 'bg-white text-slate-900 shadow-sm'
                        : 'text-slate-500 hover:text-slate-700'
                    }`}
                  >
                    {option.label}
                  </button>
                ))}
              </div>
            </div>

            {mode === 'day' && (
              <Input
                label="Día"
                type="date"
                value={dayDate}
                onChange={(event) => setDayDate(event.target.value)}
                required
              />
            )}

            {mode === 'range' && (
              <div className="grid gap-4 sm:grid-cols-2">
                <Input
                  label="Desde"
                  type="date"
                  value={rangeStart}
                  onChange={(event) => setRangeStart(event.target.value)}
                  error={errors.rangeStart}
                  required
                />
                <Input
                  label="Hasta (incluido)"
                  type="date"
                  value={rangeEnd}
                  onChange={(event) => setRangeEnd(event.target.value)}
                  error={errors.rangeEnd}
                  required
                />
              </div>
            )}

            {mode === 'hours' && (
              <div className="grid gap-4 sm:grid-cols-3">
                <Input
                  label="Día"
                  type="date"
                  value={hoursDate}
                  onChange={(event) => setHoursDate(event.target.value)}
                  error={errors.hoursDate}
                  required
                />
                <Input
                  label="Desde"
                  type="time"
                  step="300"
                  value={startTime}
                  onChange={(event) => setStartTime(event.target.value)}
                  error={errors.startTime}
                  required
                />
                <Input
                  label="Hasta"
                  type="time"
                  step="300"
                  value={endTime}
                  onChange={(event) => setEndTime(event.target.value)}
                  error={errors.endTime}
                  required
                />
              </div>
            )}

            {mode === 'hours' && (
              <p className="text-xs text-slate-500">
                Para bloquear un tramo que cruza la medianoche, crea dos bloqueos.
              </p>
            )}

            <Textarea
              label="Motivo (opcional)"
              rows={2}
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              placeholder="Vacaciones, médico, descanso…"
            />

            <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
              <Button type="submit" loading={submitting}>
                Crear bloqueo
              </Button>
            </div>
          </form>
        )}
      </Card>

      <div className="mt-8">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h3 className="text-sm font-bold text-slate-900">Bloqueos del profesional</h3>
          {blocks.length > 0 && (
            <span className="text-xs text-slate-500">{blocks.length} bloqueo(s)</span>
          )}
        </div>

        {timeOffs.errorMessage && (
          <Alert tone="error" className="mt-3" title="No hemos podido cargar los bloqueos">
            {timeOffs.errorMessage}
          </Alert>
        )}

        {listState === 'loading' && <LoadingBlock label="Cargando bloqueos…" className="mt-3" />}

        {listState === 'empty' && (
          <EmptyState
            icon={Palmtree}
            title="Sin bloqueos"
            description="Este profesional tiene toda su disponibilidad abierta."
            className="mt-3"
          />
        )}

        {listState === 'data' && (
          <div className="mt-3 space-y-3">
            {blocks.map((block) => (
              <Card key={block.id} className="p-4">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-sm font-bold text-slate-900">{blockLabel(block)}</p>
                    <p className="mt-1 text-sm text-slate-600">
                      {block.reason || 'Sin motivo indicado'}
                    </p>
                  </div>
                  <Button
                    variant="danger-ghost"
                    size="xs"
                    onClick={() => setDeleteTarget(block)}
                  >
                    Eliminar
                  </Button>
                </div>
              </Card>
            ))}
          </div>
        )}
      </div>

      <Modal
        open={conflictsOpen}
        onClose={() => setConflictsOpen(false)}
        size="lg"
        title="Citas afectadas por el bloqueo"
        description={
          conflicts.length > 0
            ? 'El bloqueo ya está activo. Puedes cancelar las citas una a una o dejarlas como están.'
            : 'El bloqueo ya está activo y no quedan citas afectadas.'
        }
        footer={
          <div className="flex justify-end">
            <Button variant="secondary" onClick={() => setConflictsOpen(false)}>
              {conflicts.length > 0 ? 'Dejarlas todas' : 'Cerrar'}
            </Button>
          </div>
        }
      >
        {conflicts.length === 0 ? (
          <Alert tone="success" title="Sin conflictos pendientes">
            No queda ninguna cita activa dentro de este bloqueo.
          </Alert>
        ) : (
          <div className="space-y-3">
            {conflicts.map((appointment) => (
              <Card key={appointment.id} className="p-4">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-sm font-bold text-slate-900">
                      {formatDateTime(appointment.appointmentDateTime)}
                    </p>
                    <p className="mt-1 text-sm text-slate-700">
                      {appointment.clientName} · {appointment.serviceOfferingName}
                    </p>
                    <p className="mt-0.5 text-xs text-slate-500">
                      con {appointment.employeeName}
                      {appointment.clientPhone
                        ? ` · ${formatPhoneDisplay(appointment.clientPhone)}`
                        : ''}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge status={appointment.status} />
                    <Button
                      variant="danger-ghost"
                      size="xs"
                      onClick={() => setCancelTarget(appointment)}
                    >
                      Cancelar cita
                    </Button>
                  </div>
                </div>
              </Card>
            ))}
            <p className="text-xs text-slate-500">
              Al cancelar una cita se envía el aviso por email si el cliente o el invitado tienen
              dirección.
            </p>
          </div>
        )}
      </Modal>

      <Modal
        open={Boolean(cancelTarget)}
        onClose={() => {
          if (!busyCancel) setCancelTarget(null)
        }}
        size="sm"
        title="Cancelar cita afectada"
        description={
          cancelTarget
            ? `${cancelTarget.clientName} · ${formatDateTime(cancelTarget.appointmentDateTime)}`
            : undefined
        }
        footer={
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={() => setCancelTarget(null)} disabled={busyCancel}>
              Volver
            </Button>
            <Button
              variant="danger"
              loading={busyCancel}
              onClick={() => cancelConflict(cancelTarget)}
            >
              Sí, cancelar cita
            </Button>
          </div>
        }
      >
        <p className="text-sm text-slate-600">
          La cita pasará a cancelada y se enviará el aviso si hay email. El bloqueo se mantiene.
        </p>
      </Modal>

      <Modal
        open={Boolean(deleteTarget)}
        onClose={() => {
          if (!busyDelete) setDeleteTarget(null)
        }}
        size="sm"
        title="Eliminar bloqueo"
        description={deleteTarget ? blockLabel(deleteTarget) : undefined}
        footer={
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={() => setDeleteTarget(null)} disabled={busyDelete}>
              Volver
            </Button>
            <Button variant="danger" loading={busyDelete} onClick={confirmDelete}>
              Sí, eliminar
            </Button>
          </div>
        }
      >
        <p className="text-sm text-slate-600">
          El profesional volverá a estar disponible en ese tramo. Esta acción no modifica las
          citas existentes.
        </p>
      </Modal>
    </div>
  )
}
