import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight } from 'lucide-react'
import QRCode from 'qrcode'
import { businessApi } from '../../api'
import { useAuth } from '../../auth/AuthContext'
import { useOwner } from './OwnerContext'
import { useToast } from '../../hooks/useToast'
import { extractApiError } from '../../lib/errors'
import { CATEGORIES, getCategoryMeta } from '../../lib/domain'
import { Card } from '../../components/ui/Card'
import Button, { buttonClasses } from '../../components/ui/Button'
import { Input, Select } from '../../components/ui/FormControls'
import { Alert } from '../../components/ui/Feedback'
import BusinessHoursEditor from '../../components/owner/BusinessHoursEditor'
import {
  formatBusinessHoursSummary,
  normalizeBusinessShifts,
  summarizeBusinessShifts,
  validateBusinessShifts,
} from '../../lib/businessHours'
import {
  formatPhoneDisplay,
  isValidPhone,
  normalizePhone,
  validatePhone,
} from '../../lib/phone'

const SLUG_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/
const RESERVED_SLUGS = new Set(['api', 'admin', 'negocio', 'panel', 'login'])

const EMPTY = {
  name: '',
  address: '',
  phone: '',
  category: '',
  openingHours: '',
  slotStepMinutes: '15',
  appointmentMarginMinutes: '0',
  shifts: [],
}

const DETAIL_FIELDS = [
  'name',
  'address',
  'phone',
  'openingHours',
  'slotStepMinutes',
  'appointmentMarginMinutes',
]

const SLOT_STEP_OPTIONS = ['5', '10', '15', '20', '30', '60']
const MARGIN_OPTIONS = ['0', '5', '10', '15', '30']

function detailsFromBusiness(business) {
  return {
    name: business?.name || '',
    address: business?.address || '',
    phone: formatPhoneDisplay(business?.phone),
    openingHours: business?.openingHours || '',
    slotStepMinutes: String(business?.slotStepMinutes ?? 15),
    appointmentMarginMinutes: String(business?.appointmentMarginMinutes ?? 0),
    shifts: normalizeBusinessShifts(business?.shifts),
  }
}

function sameShifts(left, right) {
  return JSON.stringify(left || []) === JSON.stringify(right || [])
}

function sameDetails(left, right) {
  const scalarFields = DETAIL_FIELDS.filter((field) => field !== 'shifts')
  return (
    scalarFields.every(
      (field) => String(left[field] ?? '').trim() === String(right[field] ?? '').trim(),
    ) && sameShifts(left.shifts, right.shifts)
  )
}

function shiftsPayload(shifts) {
  return (shifts || []).map((shift) => ({
    dayOfWeek: shift.dayOfWeek,
    startTime: `${shift.startTime}:00`,
    endTime: `${shift.endTime}:00`,
  }))
}

/**
 * Alta y resumen de la ficha del negocio.
 *
 * POST /api/businesses sólo admite BUSINESS_OWNER (el owner se toma del token,
 * nunca del body). El backend ya expone PATCH /api/businesses/{id}, pero la
 * interfaz todavía no ofrece edición: aquí la ficha es de sólo lectura una vez
 * creada.
 */
export default function OwnerBusinessPage() {
  const { business, reload } = useOwner()

  if (business) return <BusinessSummary business={business} onUpdated={reload} />

  return <CreateBusinessForm onCreated={reload} />
}

function BusinessSummary({ business, onUpdated }) {
  const meta = getCategoryMeta(business.category)
  const toast = useToast()
  const [slug, setSlug] = useState(business.slug || '')
  const [slugError, setSlugError] = useState(null)
  const [savingSlug, setSavingSlug] = useState(false)
  const [qrDataUrl, setQrDataUrl] = useState('')

  const [details, setDetails] = useState(() => detailsFromBusiness(business))
  const [initialDetails, setInitialDetails] = useState(() => detailsFromBusiness(business))
  const [editingDetails, setEditingDetails] = useState(false)
  const [detailErrors, setDetailErrors] = useState({})
  const [detailError, setDetailError] = useState(null)
  const [savingDetails, setSavingDetails] = useState(false)

  const publicPath = business.slug
    ? `/negocio/${business.slug}`
    : `/businesses/${business.id}`
  const publicUrl = `${window.location.origin}${publicPath}`

  // El input se resincroniza cuando el panel recarga el negocio tras guardar.
  useEffect(() => {
    setSlug(business.slug || '')
  }, [business.slug])

  // Tras guardar o al cambiar de negocio, el formulario parte del dato vigente.
  useEffect(() => {
    const next = detailsFromBusiness(business)
    setInitialDetails(next)
    setDetails(next)
  }, [business])

  // QR generado en el propio navegador: no se envía el enlace a terceros.
  useEffect(() => {
    let active = true
    QRCode.toDataURL(publicUrl, { width: 512, margin: 2, errorCorrectionLevel: 'M' })
      .then((url) => {
        if (active) setQrDataUrl(url)
      })
      .catch(() => {
        if (active) setQrDataUrl('')
      })
    return () => {
      active = false
    }
  }, [publicUrl])

  const copyLink = async () => {
    try {
      await navigator.clipboard.writeText(publicUrl)
      toast.success('Enlace copiado al portapapeles.')
    } catch {
      toast.error('No hemos podido copiar el enlace.')
    }
  }

  const detailsDirty = !sameDetails(details, initialDetails)

  const updateDetail = (field) => (event) => {
    setDetails((current) => ({ ...current, [field]: event.target.value }))
    setDetailErrors((current) => ({ ...current, [field]: undefined }))
  }

  const startEditingDetails = () => {
    setDetails(initialDetails)
    setDetailErrors({})
    setDetailError(null)
    setEditingDetails(true)
  }

  const cancelEditingDetails = () => {
    setDetails(initialDetails)
    setDetailErrors({})
    setDetailError(null)
    setEditingDetails(false)
  }

  const validateDetails = () => {
    const next = {}
    if (!details.name.trim()) next.name = 'Escribe el nombre del negocio.'
    if (!details.address.trim()) next.address = 'Escribe la dirección.'
    // Un telefono antiguo invalido se conserva tal cual si no se toca.
    const legacyUnchanged =
      Boolean(initialDetails.phone) &&
      details.phone.trim() === initialDetails.phone.trim() &&
      !isValidPhone(initialDetails.phone)
    const phoneError = validatePhone(details.phone)
    if (phoneError && !legacyUnchanged) next.phone = phoneError
    const hasShifts = details.shifts.length > 0
    if (!hasShifts && !details.openingHours.trim()) {
      next.shifts = 'Añade al menos un turno de apertura o indica el horario en texto.'
    } else if (hasShifts) {
      const shiftsError = validateBusinessShifts(details.shifts)
      if (shiftsError) next.shifts = shiftsError
    }
    setDetailErrors(next)
    return Object.keys(next).length === 0
  }

  const handleDetailsSubmit = async (event) => {
    event.preventDefault()
    setDetailError(null)
    if (!validateDetails()) return

    setSavingDetails(true)
    try {
      const shifts = shiftsPayload(details.shifts)
      const fallbackText =
        details.openingHours.trim() || summarizeBusinessShifts(details.shifts)
      const updated = await businessApi.updateBusiness(business.id, {
        name: details.name.trim(),
        address: details.address.trim(),
        phone: normalizePhone(details.phone) ?? details.phone.trim(),
        openingHours: fallbackText,
        // La categoría no se edita aquí, pero el PATCH la exige: enviamos la actual.
        category: business.category,
        // Si el intervalo no cambia, null conserva el valor guardado (también
        // si es un valor legado que no está entre las opciones nuevas).
        slotStepMinutes:
          details.slotStepMinutes === initialDetails.slotStepMinutes
            ? null
            : Number(details.slotStepMinutes),
        appointmentMarginMinutes: Number(details.appointmentMarginMinutes),
        shifts,
        // Sin slug: renombrar no cambia el enlace público.
      })
      const next = detailsFromBusiness(updated)
      setInitialDetails(next)
      setDetails(next)
      setEditingDetails(false)
      toast.success('Datos del negocio guardados.')
      onUpdated?.()
    } catch (error) {
      setDetailError(extractApiError(error, 'No hemos podido guardar los datos del negocio.'))
    } finally {
      setSavingDetails(false)
    }
  }

  const handleSlugSubmit = async (event) => {
    event.preventDefault()
    const normalized = slug.trim().toLowerCase()

    if (normalized === business.slug) {
      setSlugError(null)
      toast.info('Ese ya es tu enlace actual.')
      return
    }
    if (normalized.length > 80 || !SLUG_PATTERN.test(normalized)) {
      setSlugError(
        'Usa solo minúsculas, números y guiones simples (sin guion al principio ni al final).',
      )
      return
    }
    if (RESERVED_SLUGS.has(normalized)) {
      setSlugError('Ese enlace está reservado. Elige otro.')
      return
    }

    setSlugError(null)
    setSavingSlug(true)
    try {
      await businessApi.updateBusiness(business.id, {
        name: business.name,
        address: business.address,
        phone: business.phone,
        category: business.category,
        openingHours: business.openingHours,
        // null conserva el intervalo y el margen actuales (también valores legados).
        slotStepMinutes: null,
        appointmentMarginMinutes: null,
        slug: normalized,
      })
      toast.success('Enlace actualizado.')
      onUpdated?.()
    } catch (error) {
      setSlugError(extractApiError(error, 'No hemos podido actualizar el enlace.'))
    } finally {
      setSavingSlug(false)
    }
  }

  return (
    <Card className="overflow-hidden">
      <div className={`bg-gradient-to-br ${meta?.tint} px-6 py-7`}>
        <div className="flex items-start gap-4">
          {meta?.Icon && (
            <meta.Icon
              className={`h-10 w-10 shrink-0 ${meta.iconClass}`}
              strokeWidth={1.75}
              aria-hidden="true"
            />
          )}
          <div className="min-w-0">
            <h2 className="text-xl font-extrabold tracking-tight text-slate-900">
              {business.name}
            </h2>
            <p className="mt-1 text-sm font-medium text-slate-600">{business.category}</p>
          </div>
        </div>
      </div>

      {editingDetails ? (
        <form
          onSubmit={handleDetailsSubmit}
          noValidate
          className="space-y-4 border-t border-slate-100 p-6"
        >
          <div>
            <h3 className="text-sm font-bold text-slate-900">Editar datos del negocio</h3>
            <p className="mt-1 text-sm text-slate-500">
              La categoría se mantiene y el enlace público no cambia al renombrar el negocio.
            </p>
          </div>

          {detailError && <Alert tone="error">{detailError}</Alert>}

          <Input
            label="Nombre del negocio"
            value={details.name}
            onChange={updateDetail('name')}
            error={detailErrors.name}
            placeholder="Studio Bella"
            required
          />

          <Input
            label="Dirección"
            value={details.address}
            onChange={updateDetail('address')}
            error={detailErrors.address}
            placeholder="Calle Mayor 12, Madrid"
            required
          />

          <div className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Teléfono"
              type="tel"
              inputMode="tel"
              autoComplete="tel"
              value={details.phone}
              onChange={updateDetail('phone')}
              error={detailErrors.phone}
              placeholder="600 123 456"
              required
            />
            {details.shifts.length === 0 && (
              <Input
                label="Horario en texto (respaldo)"
                value={details.openingHours}
                onChange={updateDetail('openingHours')}
                error={detailErrors.openingHours}
                placeholder="09:00-18:00"
              />
            )}
          </div>

          <BusinessHoursEditor
            value={details.shifts}
            onChange={(shifts) => {
              setDetails((current) => ({ ...current, shifts }))
              setDetailErrors((current) => ({ ...current, shifts: undefined }))
            }}
            error={detailErrors.shifts}
          />

          <Select
            label="Cada cuánto se ofrecen horas"
            value={details.slotStepMinutes}
            onChange={updateDetail('slotStepMinutes')}
            hint="Cada cuántos minutos pueden empezar las citas. Con 15 se ofrecen las 09:00, 09:15, 09:30… Por ejemplo, un servicio de 30 minutos puede empezar cada 15 minutos. Por defecto, 15 minutos."
          >
            {SLOT_STEP_OPTIONS.map((value) => (
              <option key={value} value={value}>
                {value} minutos
              </option>
            ))}
            {!SLOT_STEP_OPTIONS.includes(details.slotStepMinutes) && (
              <option value={details.slotStepMinutes}>
                {details.slotStepMinutes} minutos (actual)
              </option>
            )}
          </Select>

          <details className="rounded-xl border border-slate-200 bg-slate-50/60">
            <summary className="flex min-h-11 cursor-pointer items-center px-3.5 text-sm font-semibold text-slate-700">
              Opciones avanzadas
            </summary>
            <div className="border-t border-slate-200 p-4">
              <Select
                label="Descanso entre citas"
                value={details.appointmentMarginMinutes}
                onChange={updateDetail('appointmentMarginMinutes')}
                hint="Minutos libres después de cada cita antes de que empiece la siguiente. Con 0, la próxima puede empezar justo al terminar. Por ejemplo, con un servicio de 30 minutos y 10 de descanso, la siguiente puede empezar 40 minutos después. Por defecto, 0 minutos."
              >
                {MARGIN_OPTIONS.map((value) => (
                  <option key={value} value={value}>
                    {value === '0' ? 'Sin descanso (0 min)' : `${value} minutos`}
                  </option>
                ))}
                {!MARGIN_OPTIONS.includes(details.appointmentMarginMinutes) && (
                  <option value={details.appointmentMarginMinutes}>
                    {details.appointmentMarginMinutes} minutos (actual)
                  </option>
                )}
              </Select>
            </div>
          </details>

          <p className="text-xs leading-relaxed text-slate-500">
            «Cada cuánto se ofrecen horas» decide cada cuánto pueden empezar las citas;
            «Descanso entre citas» deja tiempo libre entre una cita y la siguiente.
          </p>

          <p className="text-xs text-slate-500">
            Categoría: <strong className="text-slate-700">{business.category}</strong>. No se
            puede cambiar desde aquí.
          </p>

          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button
              type="button"
              variant="ghost"
              onClick={cancelEditingDetails}
              disabled={savingDetails}
            >
              Cancelar
            </Button>
            <Button type="submit" loading={savingDetails} disabled={!detailsDirty}>
              Guardar cambios
            </Button>
          </div>
        </form>
      ) : (
        <div className="border-t border-slate-100 p-6">
          <dl className="grid gap-5 sm:grid-cols-2">
            <Detail label="Dirección" value={business.address} />
            <Detail label="Teléfono" value={formatPhoneDisplay(business.phone)} />
            <Detail
              label="Horario de apertura"
              value={
                business.shifts?.length
                  ? formatBusinessHoursSummary(business.shifts, business.openingHours)
                  : business.openingHours
              }
            />
            <Detail
              label="Cada cuánto se ofrecen horas"
              value={`${business.slotStepMinutes ?? 15} min`}
            />
            <Detail
              label="Descanso entre citas"
              value={
                business.appointmentMarginMinutes
                  ? `${business.appointmentMarginMinutes} min`
                  : 'Sin descanso (0 min)'
              }
            />
            <Detail label="Propietario" value={business.ownerName} />
          </dl>

          <div className="mt-5 flex flex-wrap items-center gap-3">
            <Button variant="secondary" onClick={startEditingDetails}>
              Editar datos
            </Button>
            <p className="text-xs text-slate-500">
              El nombre y el enlace público son independientes: cambiar el nombre no rompe el QR.
            </p>
          </div>
        </div>
      )}

      <div className="border-t border-slate-100 p-6">
        <div className="flex flex-wrap items-start justify-between gap-6">
          <div className="min-w-0 flex-1">
            <h3 className="text-sm font-bold text-slate-900">Tu enlace</h3>
            <p className="mt-1 text-sm text-slate-500">
              Comparte esta dirección con tus clientes. El QR se genera en tu navegador y puedes
              descargarlo para imprimirlo.
            </p>

            <div className="mt-3 flex flex-wrap items-center gap-2">
              <code className="min-w-0 flex-1 truncate rounded-lg bg-slate-100 px-3 py-2 text-xs text-slate-700">
                {publicUrl}
              </code>
              <Button size="sm" variant="secondary" onClick={copyLink}>
                Copiar
              </Button>
              <Link to={publicPath} className={buttonClasses({ variant: 'soft', size: 'sm' })}>
                Abrir
              </Link>
            </div>

            <form onSubmit={handleSlugSubmit} noValidate className="mt-5">
              <div className="flex flex-wrap items-start gap-3">
                <Input
                  label="Personalizar enlace"
                  value={slug}
                  onChange={(event) => {
                    setSlug(event.target.value.toLowerCase())
                    setSlugError(null)
                  }}
                  error={slugError}
                  hint="Solo minúsculas, números y guiones. Ej.: peluqueria-demo."
                  className="min-w-0 flex-1"
                />
                <Button type="submit" loading={savingSlug} className="mt-6">
                  Guardar enlace
                </Button>
              </div>
            </form>
            <p className="mt-2 text-xs text-slate-500">
              Cambiar el nombre del negocio no cambia este enlace.
            </p>
          </div>

          <div className="flex flex-col items-center gap-2">
            {qrDataUrl ? (
              <img
                src={qrDataUrl}
                alt={`Código QR de ${publicUrl}`}
                className="h-36 w-36 rounded-xl border border-slate-200 bg-white p-1.5"
              />
            ) : (
              <div className="flex h-36 w-36 items-center justify-center rounded-xl border border-dashed border-slate-300 text-xs text-slate-400">
                Generando QR…
              </div>
            )}
            {qrDataUrl && (
              <a
                href={qrDataUrl}
                download={`qr-${business.slug || business.id}.png`}
                className={buttonClasses({ variant: 'secondary', size: 'sm' })}
              >
                Descargar QR
              </a>
            )}
          </div>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 bg-slate-50/70 px-6 py-4">
        <Link
          to={publicPath}
          className="inline-flex items-center gap-1 text-sm font-semibold text-brand-700 hover:text-brand-800"
        >
          Ver la ficha pública
          <ArrowRight className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
        </Link>
        <span className="text-sm text-slate-400">·</span>
        <span className="text-xs text-slate-500">
          Los cambios en los datos no alteran el enlace público ni las citas existentes.
        </span>
      </div>
    </Card>
  )
}

function Detail({ label, value }) {
  return (
    <div>
      <dt className="text-xs font-medium tracking-wide text-slate-500 uppercase">{label}</dt>
      <dd className="mt-1 font-medium text-slate-900">{value}</dd>
    </div>
  )
}

function CreateBusinessForm({ onCreated }) {
  const toast = useToast()
  const { user } = useAuth()
  const [form, setForm] = useState(EMPTY)
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  const validate = () => {
    const next = {}
    if (!form.name.trim()) next.name = 'Escribe el nombre del negocio.'
    if (!form.address.trim()) next.address = 'Escribe la dirección.'
    const phoneError = validatePhone(form.phone)
    if (phoneError) next.phone = phoneError
    if (!form.category) next.category = 'Elige la categoría del negocio.'
    if (form.shifts.length === 0) {
      next.shifts = 'Añade al menos un turno de apertura para mostrar el horario.'
    } else {
      const shiftsError = validateBusinessShifts(form.shifts)
      if (shiftsError) next.shifts = shiftsError
    }
    setErrors(next)
    return Object.keys(next).length === 0
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    setFormError(null)
    if (!validate()) return

    setSubmitting(true)
    try {
      const payload = {
        name: form.name.trim(),
        address: form.address.trim(),
        phone: normalizePhone(form.phone),
        category: form.category,
        openingHours: summarizeBusinessShifts(form.shifts),
        slotStepMinutes: Number(form.slotStepMinutes),
        appointmentMarginMinutes: Number(form.appointmentMarginMinutes),
        shifts: shiftsPayload(form.shifts),
      }
      const created = await businessApi.createBusiness(payload)
      toast.success('¡Negocio creado! Ya puedes añadir servicios y equipo.')
      setForm(EMPTY)
      onCreated?.()
      return created
    } catch (error) {
      setFormError(extractApiError(error, 'No hemos podido crear el negocio.'))
    } finally {
      setSubmitting(false)
    }
  }

  const update = (field) => (event) => {
    setForm((current) => ({ ...current, [field]: event.target.value }))
    setErrors((current) => ({ ...current, [field]: undefined }))
  }

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]">
      <Card className="p-6 sm:p-8">
        <h2 className="text-lg font-bold tracking-tight text-slate-900">Crea la ficha de tu negocio</h2>
        <p className="mt-1.5 text-sm text-slate-500">
          La categoría determina cómo aparecerán tus negocios en el listado de clientes, así que
          elige con cuidado.
        </p>

        <form onSubmit={handleSubmit} noValidate className="mt-6 space-y-4">
          {formError && <Alert tone="error">{formError}</Alert>}

          <Input
            label="Nombre del negocio"
            value={form.name}
            onChange={update('name')}
            error={errors.name}
            placeholder="Studio Bella"
            required
          />

          <Input
            label="Dirección"
            value={form.address}
            onChange={update('address')}
            error={errors.address}
            placeholder="Calle Mayor 12, Madrid"
            required
          />

          <div className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Teléfono"
              type="tel"
              inputMode="tel"
              autoComplete="tel"
              value={form.phone}
              onChange={update('phone')}
              error={errors.phone}
              placeholder="600 123 456"
              required
            />
          </div>

          <BusinessHoursEditor
            value={form.shifts}
            onChange={(shifts) => {
              setForm((current) => ({ ...current, shifts }))
              setErrors((current) => ({ ...current, shifts: undefined }))
            }}
            error={errors.shifts}
          />

          <Select
            label="Categoría"
            value={form.category}
            onChange={update('category')}
            error={errors.category}
            placeholder="Selecciona una categoría"
            required
            hint="Las mismas categorías del filtro de clientes."
          >
            {CATEGORIES.map((category) => (
              <option key={category.value} value={category.value}>
                {category.value}
              </option>
            ))}
          </Select>

          <Select
            label="Cada cuánto se ofrecen horas"
            value={form.slotStepMinutes}
            onChange={update('slotStepMinutes')}
            hint="Cada cuántos minutos pueden empezar las citas. Con 15 se ofrecen las 09:00, 09:15, 09:30… Por ejemplo, un servicio de 30 minutos puede empezar cada 15 minutos. Por defecto, 15 minutos."
          >
            {SLOT_STEP_OPTIONS.map((value) => (
              <option key={value} value={value}>
                {value} minutos
              </option>
            ))}
          </Select>

          <details className="rounded-xl border border-slate-200 bg-slate-50/60">
            <summary className="flex min-h-11 cursor-pointer items-center px-3.5 text-sm font-semibold text-slate-700">
              Opciones avanzadas
            </summary>
            <div className="border-t border-slate-200 p-4">
              <Select
                label="Descanso entre citas"
                value={form.appointmentMarginMinutes}
                onChange={update('appointmentMarginMinutes')}
                hint="Minutos libres después de cada cita antes de que empiece la siguiente. Con 0, la próxima puede empezar justo al terminar. Por ejemplo, con un servicio de 30 minutos y 10 de descanso, la siguiente puede empezar 40 minutos después. Por defecto, 0 minutos."
              >
                {MARGIN_OPTIONS.map((value) => (
                  <option key={value} value={value}>
                    {value === '0' ? 'Sin descanso (0 min)' : `${value} minutos`}
                  </option>
                ))}
              </Select>
            </div>
          </details>

          <Button type="submit" loading={submitting} size="lg">
            {submitting ? 'Creando…' : 'Crear negocio'}
          </Button>
        </form>
      </Card>

      <div className="space-y-4">
        <Alert tone="info" title="Cómo encaja con el backend">
          <ul className="mt-1 list-disc space-y-1.5 pl-4">
            <li>El propietario se toma del token: no se puede suplantar.</li>
            <li>La cuenta debe tener el rol de propietario para crear la ficha.</li>
            <li>La categoría se mantiene al editar los datos del negocio.</li>
          </ul>
        </Alert>

        <Card className="p-5">
          <h3 className="text-sm font-bold text-slate-900">Siguientes pasos</h3>
          <ol className="mt-3 space-y-2.5 text-sm text-slate-600">
            {[
              'Añade tus servicios con precio y duración.',
              'Registra a tu equipo y su horario semanal.',
              'Gestiona las citas que lleguen desde la web.',
            ].map((text, index) => (
              <li key={text} className="flex gap-3">
                <span className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-brand-100 text-xs font-bold text-brand-700">
                  {index + 1}
                </span>
                {text}
              </li>
            ))}
          </ol>
          {user?.name && (
            <p className="mt-4 border-t border-slate-100 pt-3 text-xs text-slate-500">
              Tu ficha quedará asociada a <strong>{user.name}</strong>.
            </p>
          )}
        </Card>
      </div>
    </div>
  )
}
