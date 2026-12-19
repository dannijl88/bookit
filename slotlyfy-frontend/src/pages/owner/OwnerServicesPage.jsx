import { useEffect, useRef, useState } from 'react'
import { Scissors } from 'lucide-react'
import { businessApi, ownerApi } from '../../api'
import useAsync from '../../hooks/useAsync'
import { useToast } from '../../hooks/useToast'
import { extractApiError } from '../../lib/errors'
import { resolveListState } from '../../lib/viewState'
import { formatDuration, formatPrice } from '../../lib/format'
import { Card } from '../../components/ui/Card'
import Button from '../../components/ui/Button'
import { Input, Textarea } from '../../components/ui/FormControls'
import { Alert, EmptyState, LoadingBlock } from '../../components/ui/Feedback'
import EmptyBusinessState from './EmptyBusinessState'
import { useOwner } from './OwnerContext'

const EMPTY = { name: '', description: '', price: '', duration: '45' }

const PRESETS = [
  { label: 'Corte + lavado', price: '24.50', duration: '45' },
  { label: 'Color completo', price: '69.00', duration: '120' },
  { label: 'Manicura', price: '18.00', duration: '45' },
  { label: 'Masaje 30 min', price: '32.00', duration: '30' },
]

export default function OwnerServicesPage() {
  const { business } = useOwner()
  const toast = useToast()

  const [form, setForm] = useState(EMPTY)
  const [employeeIds, setEmployeeIds] = useState(null)
  const [editingId, setEditingId] = useState(null)
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [busyId, setBusyId] = useState(null)
  const formPanelRef = useRef(null)

  useEffect(() => {
    if (editingId === null) return
    formPanelRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
  }, [editingId])

  const services = useAsync(
    () => (business ? businessApi.getBusinessServices(business.id) : Promise.resolve([])),
    [business?.id],
    { immediate: Boolean(business) },
  )
  const employees = useAsync(
    () => (business ? businessApi.getBusinessEmployees(business.id) : Promise.resolve([])),
    [business?.id],
    { immediate: Boolean(business) },
  )

  if (!business) return <EmptyBusinessState />

  const employeeList = (employees.data || []).filter((item) => item.active !== false)
  const selectedEmployeeIds =
    employeeIds === null ? employeeList.map((item) => item.id) : employeeIds

  const list = services.data || []
  const listState = resolveListState({
    loading: services.loading,
    error: Boolean(services.errorMessage),
    count: list.length,
  })

  /**
   * Validación local obligatoria: el backend no devuelve los mensajes de Bean
   * Validation, y exige price >= 0.1 y duration >= 5 minutos.
   */
  const validate = () => {
    const next = {}
    if (!form.name.trim()) next.name = 'Escribe el nombre del servicio.'
    if (!form.description.trim()) next.description = 'Describe el servicio.'

    if (selectedEmployeeIds.length === 0) {
      next.employeeIds = 'Elige al menos un profesional que ofrezca este servicio.'
    }

    const price = Number(form.price)
    if (!form.price.trim()) next.price = 'Indica el precio.'
    else if (!Number.isFinite(price) || price < 0.1) next.price = 'El precio mínimo es 0,10 €.'

    const duration = Number(form.duration)
    if (!form.duration.trim()) next.duration = 'Indica la duración.'
    else if (!Number.isInteger(duration) || duration < 5 || duration % 5 !== 0) {
      next.duration = 'La duración mínima es de 5 minutos y debe ser múltiplo de 5.'
    }

    setErrors(next)
    return Object.keys(next).length === 0
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    setFormError(null)
    if (!validate()) return

    const payload = {
      name: form.name.trim(),
      description: form.description.trim(),
      price: Number(form.price),
      duration: Number(form.duration),
      employeeIds: selectedEmployeeIds.map(Number),
    }

    setSubmitting(true)
    try {
      if (editingId !== null) {
        await ownerApi.updateService(editingId, payload)
        toast.success(`Servicio "${payload.name}" actualizado.`)
      } else {
        await ownerApi.createService({ businessId: business.id, ...payload })
        toast.success(`Servicio "${payload.name}" añadido.`)
      }
      setForm(EMPTY)
      setEmployeeIds(null)
      setEditingId(null)
      setErrors({})
      services.reload()
    } catch (error) {
      setFormError(
        extractApiError(
          error,
          editingId !== null
            ? 'No hemos podido guardar los cambios del servicio.'
            : 'No hemos podido crear el servicio.',
        ),
      )
    } finally {
      setSubmitting(false)
    }
  }

  const startEdit = (service) => {
    setEditingId(service.id)
    setForm({
      name: service.name || '',
      description: service.description || '',
      price: service.price != null ? String(service.price) : '',
      duration: service.duration != null ? String(service.duration) : '',
    })
    const activeIds = new Set(employeeList.map((item) => Number(item.id)))
    const assigned = Array.isArray(service.employeeIds) ? service.employeeIds : []
    setEmployeeIds(assigned.map(Number).filter((id) => activeIds.has(id)))
    setErrors({})
    setFormError(null)
  }

  const cancelEdit = () => {
    setEditingId(null)
    setForm(EMPTY)
    setEmployeeIds(null)
    setErrors({})
    setFormError(null)
  }

  const toggleEmployee = (employeeId) => {
    const next = selectedEmployeeIds.includes(employeeId)
      ? selectedEmployeeIds.filter((id) => id !== employeeId)
      : [...selectedEmployeeIds, employeeId]
    setEmployeeIds(next)
    setErrors((current) => ({ ...current, employeeIds: undefined }))
  }

  const toggleActive = async (service) => {
    setBusyId(service.id)
    try {
      await ownerApi.setServiceActive(service.id, !service.active)
      toast.success(service.active ? 'Servicio desactivado.' : 'Servicio activado.')
      services.reload()
    } catch (error) {
      toast.error(extractApiError(error, 'No hemos podido cambiar el servicio.'))
    } finally {
      setBusyId(null)
    }
  }

  const update = (field) => (event) => {
    setForm((current) => ({ ...current, [field]: event.target.value }))
    setErrors((current) => ({ ...current, [field]: undefined }))
  }

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
      <div>
        <h2 className="text-lg font-bold tracking-tight text-slate-900">Servicios publicados</h2>
        <p className="mt-1 text-sm text-slate-500">
          Sólo los servicios activos aparecen en la ficha pública y admiten reservas.
        </p>

        {listState === 'loading' && <LoadingBlock label="Cargando servicios…" />}

        {listState === 'error' && (
          <Alert tone="error" className="mt-4">
            {services.errorMessage}
          </Alert>
        )}

        {listState === 'empty' && (
          <EmptyState
            className="mt-4"
            icon={Scissors}
            title="Todavía no tienes servicios"
            description="Añade al menos un servicio para que los clientes puedan reservar."
          />
        )}

        {listState === 'data' && (
          <div className="mt-4 space-y-3">
            {list.map((service) => (
              <Card key={service.id} className="flex flex-wrap items-center gap-4 p-4 sm:p-5">
                <div className="min-w-0 flex-1">
                  <h3 className="font-bold text-slate-900">{service.name}</h3>
                  <p className="mt-1 text-sm text-slate-500">{service.description}</p>
                  <p className="mt-1.5 text-xs font-medium text-slate-600">
                    {formatPrice(service.price)} · {formatDuration(service.duration)}
                  </p>
                </div>

                <div className="flex shrink-0 gap-2">
                  <Button variant="secondary" size="xs" onClick={() => startEdit(service)}>
                    Editar
                  </Button>
                  <Button
                    variant="secondary"
                    size="xs"
                    onClick={() => toggleActive(service)}
                    loading={busyId === service.id}
                  >
                    Desactivar
                  </Button>
                </div>
              </Card>
            ))}
          </div>
        )}

        <Alert tone="info" className="mt-5">
          <code className="text-xs">GET /api/businesses/{'{id}'}/services</code> sólo devuelve los
          servicios activos, así que un servicio desactivado deja de listarse aquí. Para volver a
          ofrecerlo hay que reactivarlo desde la base de datos o volver a crearlo.
        </Alert>
      </div>

      <Card ref={formPanelRef} className="h-fit p-5 sm:p-6">
        <h3 className="font-bold text-slate-900">
          {editingId !== null ? 'Editar servicio' : 'Nuevo servicio'}
        </h3>

        {editingId !== null && (
          <Alert tone="info" className="mt-3">
            Los cambios sólo se aplican a las citas nuevas: las citas ya reservadas conservan el
            nombre, la duración y el precio con los que se crearon.
          </Alert>
        )}

        <form onSubmit={handleSubmit} noValidate className="mt-4 space-y-4">
          {formError && <Alert tone="error">{formError}</Alert>}

          <Input
            label="Nombre"
            value={form.name}
            onChange={update('name')}
            error={errors.name}
            placeholder="Corte de pelo"
            required
          />

          <Textarea
            label="Descripción"
            rows={3}
            value={form.description}
            onChange={update('description')}
            error={errors.description}
            placeholder="Corte unisex, lavado y peinado."
            required
          />

          <div className="grid grid-cols-2 gap-3">
            <Input
              label="Precio (€)"
              type="number"
              step="0.01"
              min="0.1"
              inputMode="decimal"
              value={form.price}
              onChange={update('price')}
              error={errors.price}
              placeholder="24.50"
              required
            />
            <Input
              label="Duración (min)"
              type="number"
              step="5"
              min="5"
              inputMode="numeric"
              value={form.duration}
              onChange={update('duration')}
              error={errors.duration}
              hint="Mínimo 5 minutos, en múltiplos de 5."
              required
            />
          </div>

          <div>
            <p className="mb-1.5 text-sm font-medium text-slate-700">
              Profesionales que ofrecen este servicio <span className="text-rose-500">*</span>
            </p>
            {employees.errorMessage && (
              <Alert tone="error" className="mb-2">
                {employees.errorMessage}
              </Alert>
            )}
            {employees.loading ? (
              <p className="text-xs text-slate-500">Cargando equipo…</p>
            ) : employeeList.length === 0 ? (
              <Alert tone="warning">
                Añade primero algún profesional en la pestaña Equipo para poder guardar el
                servicio.
              </Alert>
            ) : (
              <div className="space-y-1.5">
                {employeeList.map((employee) => {
                  const checked = selectedEmployeeIds.includes(employee.id)
                  return (
                    <label
                      key={employee.id}
                      className="flex min-h-11 cursor-pointer items-center gap-3 rounded-xl border border-slate-200 px-3 py-2 text-sm text-slate-700 transition hover:border-brand-300 hover:bg-brand-50/50"
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => toggleEmployee(employee.id)}
                        className="h-5 w-5 shrink-0 rounded border-slate-300 accent-brand-600"
                      />
                      <span className="font-medium">{employee.name}</span>
                    </label>
                  )
                })}
              </div>
            )}
            {errors.employeeIds ? (
              <p className="mt-1.5 text-xs font-medium text-rose-600">{errors.employeeIds}</p>
            ) : (
              <p className="mt-1.5 text-xs text-slate-500">
                Solo estos profesionales podrán recibir citas de este servicio.
              </p>
            )}
          </div>

          {editingId === null && (
            <div>
              <p className="mb-2 text-xs font-medium text-slate-500">Plantillas rápidas</p>
              <div className="flex flex-wrap gap-2">
                {PRESETS.map((preset) => (
                  <button
                    key={preset.label}
                    type="button"
                    onClick={() => {
                      setForm({
                        name: preset.label,
                        description: '',
                        price: preset.price,
                        duration: preset.duration,
                      })
                      setEmployeeIds(null)
                      setErrors({})
                    }}
                    className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-600 transition hover:border-brand-300 hover:bg-brand-50 hover:text-brand-700"
                  >
                    {preset.label}
                  </button>
                ))}
              </div>
            </div>
          )}

          <div className="flex flex-wrap gap-2">
            {editingId !== null && (
              <Button type="button" variant="secondary" onClick={cancelEdit} disabled={submitting}>
                Cancelar edición
              </Button>
            )}
            <Button type="submit" loading={submitting} className="flex-1">
              {submitting
                ? editingId !== null
                  ? 'Guardando…'
                  : 'Añadiendo…'
                : editingId !== null
                  ? 'Guardar cambios'
                  : 'Añadir servicio'}
            </Button>
          </div>
        </form>
      </Card>
    </div>
  )
}
