import { useMemo } from 'react'
import { Plus, Trash2 } from 'lucide-react'
import { DAYS_OF_WEEK } from '../../lib/domain'
import { buildTimeOptions } from '../../lib/schedules'
import {
  normalizeTimeValue,
  shiftsForDay,
  validateBusinessShifts,
} from '../../lib/businessHours'

const TIME_OPTIONS = buildTimeOptions(15)

/**
 * Editor semanal del horario de apertura del negocio. Cada dia admite varios
 * turnos (horario partido) con selectores de 15 minutos; la validacion de
 * rango y solape se muestra al momento y la comparte el backend.
 */
export default function BusinessHoursEditor({ value = [], onChange, error }) {
  const validationError = useMemo(() => validateBusinessShifts(value), [value])

  const addShift = (dayOfWeek) => {
    const existing = shiftsForDay(value, dayOfWeek)
    const lastEnd = existing.length > 0 ? existing[existing.length - 1].endTime : ''
    const startTime = lastEnd && TIME_OPTIONS.includes(lastEnd) ? lastEnd : '09:00'
    const startIndex = TIME_OPTIONS.indexOf(startTime)
    const suggestedEnd = TIME_OPTIONS[Math.min(Math.max(startIndex, 0) + 4, TIME_OPTIONS.length - 1)]
    onChange([
      ...value,
      {
        dayOfWeek,
        startTime: startTime || '09:00',
        endTime: suggestedEnd && suggestedEnd !== startTime ? suggestedEnd : '14:00',
      },
    ])
  }

  const updateShift = (dayOfWeek, indexInDay, field, nextValue) => {
    const dayShifts = shiftsForDay(value, dayOfWeek)
    const target = dayShifts[indexInDay]
    if (!target) return
    const next = value.map((shift) =>
      shift === target ? { ...shift, [field]: normalizeTimeValue(nextValue) } : shift,
    )
    onChange(next)
  }

  const removeShift = (dayOfWeek, indexInDay) => {
    const dayShifts = shiftsForDay(value, dayOfWeek)
    const target = dayShifts[indexInDay]
    if (!target) return
    onChange(value.filter((shift) => shift !== target))
  }

  return (
    <div>
      <p className="mb-1.5 text-sm font-medium text-slate-700">Horario de apertura</p>
      <p className="mb-3 text-xs leading-relaxed text-slate-500">
        Se muestra en la ficha pública. Las horas que se pueden reservar salen del horario de
        cada profesional (pestaña Equipo).
      </p>

      <div className="divide-y divide-slate-100 rounded-xl border border-slate-200">
        {DAYS_OF_WEEK.map((day) => {
          const dayShifts = shiftsForDay(value, day.value)
          return (
            <div key={day.value} className="p-3">
              <div className="flex items-center justify-between gap-3">
                <span className="text-sm font-semibold text-slate-800">{day.label}</span>
                <button
                  type="button"
                  onClick={() => addShift(day.value)}
                  className="inline-flex min-h-11 items-center gap-1 rounded-lg px-2.5 text-xs font-semibold text-brand-700 transition hover:bg-brand-50"
                >
                  <Plus className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                  Añadir turno
                </button>
              </div>

              {dayShifts.length === 0 ? (
                <p className="mt-1 text-xs text-slate-400">Cerrado</p>
              ) : (
                <div className="mt-2 space-y-2">
                  {dayShifts.map((shift, index) => (
                    <div key={`${day.value}-${index}`} className="flex items-end gap-2">
                      <label className="min-w-0 flex-1">
                        <span className="mb-1 block text-[11px] font-medium text-slate-500">
                          Desde
                        </span>
                        <select
                          value={shift.startTime}
                          onChange={(event) =>
                            updateShift(day.value, index, 'startTime', event.target.value)
                          }
                          className="h-11 w-full rounded-xl border border-slate-300 bg-white px-3 text-base text-slate-900 focus:border-brand-500 focus:ring-4 focus:ring-brand-500/12 focus:outline-none sm:text-sm"
                        >
                          {TIME_OPTIONS.map((time) => (
                            <option key={time} value={time}>
                              {time}
                            </option>
                          ))}
                        </select>
                      </label>
                      <label className="min-w-0 flex-1">
                        <span className="mb-1 block text-[11px] font-medium text-slate-500">
                          Hasta
                        </span>
                        <select
                          value={shift.endTime}
                          onChange={(event) =>
                            updateShift(day.value, index, 'endTime', event.target.value)
                          }
                          className="h-11 w-full rounded-xl border border-slate-300 bg-white px-3 text-base text-slate-900 focus:border-brand-500 focus:ring-4 focus:ring-brand-500/12 focus:outline-none sm:text-sm"
                        >
                          {TIME_OPTIONS.map((time) => (
                            <option key={time} value={time}>
                              {time}
                            </option>
                          ))}
                        </select>
                      </label>
                      <button
                        type="button"
                        onClick={() => removeShift(day.value, index)}
                        aria-label={`Eliminar turno de ${day.label}`}
                        title="Eliminar turno"
                        className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-xl text-slate-400 transition hover:bg-rose-50 hover:text-rose-600"
                      >
                        <Trash2 className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )
        })}
      </div>

      {validationError && (
        <p className="mt-2 text-xs font-medium text-rose-600" role="alert">
          {validationError}
        </p>
      )}
      {!validationError && error && (
        <p className="mt-2 text-xs font-medium text-rose-600" role="alert">
          {error}
        </p>
      )}
    </div>
  )
}
