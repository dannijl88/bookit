import { useState } from 'react'
import { Users, X } from 'lucide-react'
import { businessApi, ownerApi } from '../../api'
import useAsync from '../../hooks/useAsync'
import { useToast } from '../../hooks/useToast'
import { extractApiError } from '../../lib/errors'
import { resolveListState } from '../../lib/viewState'
import { DAYS_OF_WEEK } from '../../lib/domain'
import {
  buildTimeOptions,
  daysNeedingOverwrite,
  shiftsOverlap,
  timeValueToMinutes,
  validateScheduleCopy,
} from '../../lib/schedules'
import { findShiftsOutsideBusinessHours } from '../../lib/businessHours'
import { slotToShortTime } from '../../lib/format'
import { Card } from '../../components/ui/Card'
import Button from '../../components/ui/Button'
import { Input, Select } from '../../components/ui/FormControls'
import { Alert, EmptyState, LoadingBlock } from '../../components/ui/Feedback'
import EmptyBusinessState from './EmptyBusinessState'
import { useOwner } from './OwnerContext'

export default function OwnerTeamPage() {
  const { business } = useOwner()
  const toast = useToast()

  const [name, setName] = useState('')
  const [nameError, setNameError] = useState(null)
  const [formError, setFormError] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  const employees = useAsync(
    () => (business ? businessApi.getBusinessEmployees(business.id) : Promise.resolve([])),
    [business?.id],
    { immediate: Boolean(business) },
  )

  const employeeIdsKey = (employees.data || []).map((item) => item.id).join(',')
  const businessShiftsKey = JSON.stringify(business?.shifts || [])
  const scheduleCheck = useAsync(
    () => {
      const team = employees.data || []
      if (!business?.shifts?.length || team.length === 0) return Promise.resolve([])
      return Promise.all(
        team.map(async (employee) => ({
          employeeId: employee.id,
          employeeName: employee.name,
          schedules: await ownerApi.getEmployeeSchedules(employee.id),
        })),
      )
    },
    [business?.id, businessShiftsKey, employeeIdsKey],
    { immediate: Boolean(business && employees.data) },
  )
  const outsideShifts = findShiftsOutsideBusinessHours(
    business?.shifts,
    scheduleCheck.data || [],
  )
  const outsideNames = [...new Set(outsideShifts.map((item) => item.employeeName))]

  if (!business) return <EmptyBusinessState />

  const list = employees.data || []
  const refreshTeam = () => {
    employees.reload()
    scheduleCheck.reload()
  }
  const listState = resolveListState({
    loading: employees.loading,
    error: Boolean(employees.errorMessage),
    count: list.length,
  })

  const handleCreate = async (event) => {
    event.preventDefault()
    setFormError(null)
    if (!name.trim()) {
      setNameError('Escribe el nombre del profesional.')
      return
    }
    setNameError(null)
    setSubmitting(true)
    try {
      await ownerApi.createEmployee({ businessId: business.id, name: name.trim() })
      toast.success(`${name.trim()} se ha unido al equipo.`)
      setName('')
      employees.reload()
    } catch (error) {
      setFormError(extractApiError(error, 'No hemos podido añadir al profesional.'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="space-y-6">
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <div>
          <h2 className="text-lg font-bold tracking-tight text-slate-900">Equipo</h2>
          <p className="mt-1 text-sm text-slate-500">
            Cada profesional necesita un horario semanal para que los clientes puedan reservar.
          </p>

          {outsideShifts.length > 0 && (
            <Alert
              tone="warning"
              className="mt-4"
              title="Hay turnos fuera del horario de apertura del negocio"
            >
              {outsideNames.join(', ')}{' '}
              {outsideNames.length === 1 ? 'tiene' : 'tienen'} turnos que caen fuera del horario
              de apertura visible. Puedes guardar los cambios igualmente: las horas reservables
              salen del horario de cada profesional.
            </Alert>
          )}

          {listState === 'loading' && <LoadingBlock label="Cargando equipo…" />}
          {listState === 'error' && (
            <Alert tone="error" className="mt-4">
              {employees.errorMessage}
            </Alert>
          )}

          {listState === 'empty' && (
            <EmptyState
              className="mt-4"
              icon={Users}
              title="Aún no hay profesionales"
              description="Añade a tu equipo para poder asignarles citas."
            />
          )}

          {listState === 'data' && (
            <div className="mt-4 space-y-4">
              {list.map((employee) => (
                <EmployeeCard
                  key={employee.id}
                  employee={employee}
                  onChanged={refreshTeam}
                />
              ))}
            </div>
          )}
        </div>

        <Card className="h-fit p-5 sm:p-6">
          <h3 className="font-bold text-slate-900">Añadir profesional</h3>

          <form onSubmit={handleCreate} className="mt-4 space-y-4">
            {formError && <Alert tone="error">{formError}</Alert>}

            <Input
              label="Nombre"
              value={name}
              onChange={(event) => {
                setName(event.target.value)
                setNameError(null)
              }}
              error={nameError}
              placeholder="Lucía Fernández"
              required
            />

            <Button type="submit" full loading={submitting}>
              {submitting ? 'Añadiendo…' : 'Añadir al equipo'}
            </Button>
          </form>
        </Card>
      </div>
    </div>
  )
}

/* --------------------------------------------------------- tarjeta equipo */

const TIME_OPTIONS = buildTimeOptions(15)

function EmployeeCard({ employee, onChanged }) {
  const toast = useToast()
  const [busy, setBusy] = useState(false)
  const [shiftError, setShiftError] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [shift, setShift] = useState({
    dayOfWeek: 'MONDAY',
    startTime: '09:00',
    endTime: '14:00',
  })
  const [copySource, setCopySource] = useState('MONDAY')
  const [copyTargets, setCopyTargets] = useState([])
  const [copyConfirmDays, setCopyConfirmDays] = useState([])
  const [copyError, setCopyError] = useState(null)
  const [copying, setCopying] = useState(false)

  const schedules = useAsync(
    () => ownerApi.getEmployeeSchedules(employee.id),
    [employee.id],
  )

  const grouped = new Map()
  const list = schedules.data || []
  list.forEach((item) => {
    if (!grouped.has(item.dayOfWeek)) grouped.set(item.dayOfWeek, [])
    grouped.get(item.dayOfWeek).push(item)
  })

  const totalHours = list.reduce((total, item) => {
    const [sh, sm] = item.startTime.split(':').map(Number)
    const [eh, em] = item.endTime.split(':').map(Number)
    return total + (eh * 60 + em - (sh * 60 + sm)) / 60
  }, 0)

  const dayShifts = grouped.get(shift.dayOfWeek) || []
  const startMinutes = timeValueToMinutes(shift.startTime)
  const endMinutes = timeValueToMinutes(shift.endTime)
  const conflictingShift =
    startMinutes != null && endMinutes != null && endMinutes > startMinutes
      ? dayShifts.find((item) =>
          shiftsOverlap(shift.startTime, shift.endTime, item.startTime, item.endTime),
        )
      : null

  let shiftValidation = null
  if (startMinutes == null || endMinutes == null) {
    shiftValidation = 'Elige una hora de inicio y una hora de fin.'
  } else if (endMinutes <= startMinutes) {
    shiftValidation = 'La hora de fin debe ser posterior a la hora de inicio.'
  } else if (conflictingShift) {
    shiftValidation = `Ese turno se solapa con el turno ${slotToShortTime(conflictingShift.startTime)}–${slotToShortTime(conflictingShift.endTime)} de ese día. Ajusta las horas o elimina el turno que coincide.`
  }

  const updateShift = (field) => (event) => {
    setShift((current) => ({ ...current, [field]: event.target.value }))
    setShiftError(null)
  }

  const addShift = async (event) => {
    event.preventDefault()
    setShiftError(null)
    if (shiftValidation) {
      setShiftError(shiftValidation)
      return
    }

    setSubmitting(true)
    try {
      await ownerApi.createSchedule({
        employeeId: employee.id,
        dayOfWeek: shift.dayOfWeek,
        startTime: `${shift.startTime}:00`,
        endTime: `${shift.endTime}:00`,
      })
      toast.success('Turno añadido.')
      schedules.reload()
      onChanged?.()
    } catch (error) {
      setShiftError(extractApiError(error, 'No hemos podido crear el turno.'))
    } finally {
      setSubmitting(false)
    }
  }

  const removeShift = async (schedule) => {
    try {
      await ownerApi.deleteSchedule(schedule.id)
      toast.success('Turno eliminado.')
      schedules.reload()
      onChanged?.()
    } catch (error) {
      toast.error(extractApiError(error, 'No hemos podido eliminar el turno.'))
    }
  }

  const toggleCopyTarget = (dayValue) => {
    setCopyConfirmDays([])
    setCopyError(null)
    setCopyTargets((current) =>
      current.includes(dayValue)
        ? current.filter((value) => value !== dayValue)
        : [...current, dayValue],
    )
  }

  const changeCopySource = (event) => {
    setCopySource(event.target.value)
    setCopyConfirmDays([])
    setCopyError(null)
  }

  const copyDayLabel = (dayValue) =>
    DAYS_OF_WEEK.find((day) => day.value === dayValue)?.label || dayValue

  const handleCopyDay = async (event) => {
    event.preventDefault()
    setCopyError(null)
    const copyValidation = validateScheduleCopy({
      sourceDay: copySource,
      targetDays: copyTargets,
      schedules: list,
    })
    if (copyValidation) {
      setCopyError(copyValidation)
      return
    }
    const occupied = daysNeedingOverwrite(copyTargets, list)
    // Antes de sobrescribir turnos existentes pedimos confirmacion explicita.
    if (occupied.length > 0 && copyConfirmDays.length === 0) {
      setCopyConfirmDays(occupied)
      return
    }

    setCopying(true)
    try {
      await ownerApi.copyScheduleDay({
        employeeId: employee.id,
        sourceDay: copySource,
        targetDays: DAYS_OF_WEEK.map((day) => day.value).filter((value) =>
          copyTargets.includes(value),
        ),
        overwrite: copyConfirmDays.length > 0 || occupied.length > 0,
      })
      toast.success('Horario copiado a los días seleccionados.')
      setCopyTargets([])
      setCopyConfirmDays([])
      schedules.reload()
      onChanged?.()
    } catch (error) {
      if (error?.response?.data?.code === 'SCHEDULE_OVERWRITE_REQUIRED') {
        setCopyConfirmDays(occupied.length > 0 ? occupied : copyTargets)
      }
      setCopyError(extractApiError(error, 'No hemos podido copiar el horario.'))
    } finally {
      setCopying(false)
    }
  }

  const toggleActive = async () => {
    setBusy(true)
    try {
      await ownerApi.setEmployeeActive(employee.id, !employee.active)
      toast.success(employee.active ? 'Profesional desactivado.' : 'Profesional activado.')
      onChanged?.()
    } catch (error) {
      toast.error(extractApiError(error, 'No hemos podido cambiar al profesional.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <Card className="p-5 sm:p-6">
      <div className="flex flex-wrap items-center gap-4">
        <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-brand-100 text-base font-bold text-brand-700">
          {employee.name.charAt(0).toUpperCase()}
        </span>
        <div className="min-w-0 flex-1">
          <h3 className="truncate font-bold text-slate-900">{employee.name}</h3>
          <p className="mt-0.5 text-xs text-slate-500">
            {list.length === 0
              ? 'Sin horario definido'
              : `${totalHours.toFixed(1).replace('.', ',')} h semanales · ${list.length} ${
                  list.length === 1 ? 'turno' : 'turnos'
                }`}
          </p>
        </div>
        <Button variant="secondary" size="xs" onClick={toggleActive} loading={busy}>
          {employee.active ? 'Desactivar' : 'Activar'}
        </Button>
      </div>

      {/* Horario semanal */}
      <div className="mt-5 grid gap-5 border-t border-slate-100 pt-5 lg:grid-cols-[minmax(0,1fr)_18rem]">
        <div>
          {schedules.loading && <LoadingBlock label="Cargando horario…" />}
          {schedules.errorMessage && (
            <Alert tone="error" className="mb-3">
              {schedules.errorMessage}
            </Alert>
          )}

          {!schedules.loading && (
            <ul className="grid gap-1 sm:grid-cols-2">
              {DAYS_OF_WEEK.map((day) => {
                const shifts = grouped.get(day.value) || []
                return (
                  <li
                    key={day.value}
                    className="flex flex-wrap items-center justify-between gap-2 rounded-lg px-2 py-1.5 text-sm"
                  >
                    <span className="font-medium text-slate-700">{day.label}</span>
                    {shifts.length === 0 ? (
                      <span className="text-xs text-slate-400">—</span>
                    ) : (
                      <span className="flex flex-wrap justify-end gap-1.5">
                        {shifts.map((item) => (
                          <button
                            key={item.id}
                            type="button"
                            onClick={() => removeShift(item)}
                            title="Eliminar turno"
                            aria-label={`Eliminar turno ${slotToShortTime(item.startTime)}–${slotToShortTime(item.endTime)}`}
                            className="group inline-flex min-h-11 items-center gap-1.5 rounded-lg bg-brand-50 px-3 py-1.5 text-xs font-semibold text-brand-700 transition hover:bg-rose-50 hover:text-rose-600"
                          >
                            {slotToShortTime(item.startTime)}–{slotToShortTime(item.endTime)}
                            <X
                              className="h-4 w-4 opacity-60 transition group-hover:opacity-100"
                              strokeWidth={1.75}
                              aria-hidden="true"
                            />
                          </button>
                        ))}
                      </span>
                    )}
                  </li>
                )
              })}
            </ul>
          )}

          {!schedules.loading && !schedules.errorMessage && (
            <div className="mt-5 border-t border-slate-100 pt-5">
              <h4 className="text-sm font-semibold text-slate-800">
                Copiar un día a otros días
              </h4>
              <p className="mt-1 text-xs leading-relaxed text-slate-500">
                Se guardan todos los días destino de una sola vez. Si alguno ya tiene turnos, te
                pediremos confirmación antes de sustituirlos.
              </p>

              {list.length === 0 ? (
                <p className="mt-3 text-xs text-slate-400">
                  Añade algún turno para poder copiarlo a otros días.
                </p>
              ) : (
                <form onSubmit={handleCopyDay} className="mt-3 space-y-3">
                  {copyError && <Alert tone="error">{copyError}</Alert>}

                  <Select label="Día origen" value={copySource} onChange={changeCopySource}>
                    {DAYS_OF_WEEK.map((day) => {
                      const count = (grouped.get(day.value) || []).length
                      const suffix =
                        count === 0
                          ? ' (sin turnos)'
                          : ` (${count} ${count === 1 ? 'turno' : 'turnos'})`
                      return (
                        <option key={day.value} value={day.value}>
                          {day.label}
                          {suffix}
                        </option>
                      )
                    })}
                  </Select>

                  <fieldset>
                    <legend className="mb-1.5 text-sm font-medium text-slate-700">
                      Días destino
                    </legend>
                    <div className="grid grid-cols-2 gap-2">
                      {DAYS_OF_WEEK.filter((day) => day.value !== copySource).map((day) => {
                        const existing = (grouped.get(day.value) || []).length
                        const checked = copyTargets.includes(day.value)
                        return (
                          <label
                            key={day.value}
                            className={`flex min-h-11 cursor-pointer items-center gap-2 rounded-xl border px-3 py-2 text-sm transition ${
                              checked
                                ? 'border-brand-300 bg-brand-50 text-brand-800'
                                : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                            }`}
                          >
                            <input
                              type="checkbox"
                              checked={checked}
                              onChange={() => toggleCopyTarget(day.value)}
                              className="h-4 w-4 shrink-0 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
                            />
                            <span className="leading-tight">
                              {day.label}
                              {existing > 0 && (
                                <span className="block text-[11px] text-amber-700">
                                  Se sobrescribirá ({existing})
                                </span>
                              )}
                            </span>
                          </label>
                        )
                      })}
                    </div>
                  </fieldset>

                  {copyConfirmDays.length > 0 ? (
                    <Alert tone="warning" title="¿Sobrescribir los días seleccionados?">
                      <p>
                        Se reemplazarán los turnos actuales de{' '}
                        {copyConfirmDays.map(copyDayLabel).join(', ')} por los de{' '}
                        {copyDayLabel(copySource)}.
                      </p>
                      <div className="mt-3 flex flex-wrap gap-2">
                        <Button type="submit" size="sm" loading={copying}>
                          Sobrescribir y copiar
                        </Button>
                        <Button
                          type="button"
                          size="sm"
                          variant="secondary"
                          onClick={() => setCopyConfirmDays([])}
                          disabled={copying}
                        >
                          Cancelar
                        </Button>
                      </div>
                    </Alert>
                  ) : (
                    <Button type="submit" variant="soft" full loading={copying}>
                      Copiar horario
                    </Button>
                  )}
                </form>
              )}
            </div>
          )}
        </div>

        <form onSubmit={addShift} className="space-y-3">
          {shiftError && <Alert tone="error">{shiftError}</Alert>}

          <Select label="Día" value={shift.dayOfWeek} onChange={updateShift('dayOfWeek')}>
            {DAYS_OF_WEEK.map((day) => (
              <option key={day.value} value={day.value}>
                {day.label}
              </option>
            ))}
          </Select>

          <div className="grid grid-cols-2 gap-3">
            <Select label="Desde" value={shift.startTime} onChange={updateShift('startTime')}>
              {TIME_OPTIONS.map((time) => (
                <option key={time} value={time}>
                  {time}
                </option>
              ))}
            </Select>
            <Select label="Hasta" value={shift.endTime} onChange={updateShift('endTime')}>
              {TIME_OPTIONS.map((time) => (
                <option key={time} value={time}>
                  {time}
                </option>
              ))}
            </Select>
          </div>

          {shiftValidation && (
            <p className="text-xs font-medium text-rose-600" role="status">
              {shiftValidation}
            </p>
          )}

          <Button
            type="submit"
            variant="soft"
            full
            loading={submitting}
            disabled={Boolean(shiftValidation) || schedules.loading}
          >
            Añadir turno
          </Button>
          <p className="text-xs leading-relaxed text-slate-500">
            Elige horas en tramos de 15 minutos. Puedes añadir varios turnos al mismo día (por
            ejemplo, 09:00–14:00 y 16:00–20:00), pero nunca pueden solaparse.
          </p>
        </form>
      </div>
    </Card>
  )
}
