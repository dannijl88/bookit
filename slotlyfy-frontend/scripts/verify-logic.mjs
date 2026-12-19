/**
 * Comprobaciones rápidas de la lógica pura (fechas, slots y paginación).
 * Se ejecuta con `npm run verify:logic` y no necesita el backend.
 */
import assert from 'node:assert/strict'
import {
  buildAppointmentDateTime,
  formatDate,
  formatDuration,
  formatPrice,
  isSlotInPast,
  normalizeSlot,
  slotToShortTime,
  toDateInputValue,
} from '../src/lib/format.js'
import {
  DEFAULT_TIME_ZONE,
  addDaysToDateValue,
  buildDayOptions,
  filterFutureSlots,
  findFirstAvailableDate,
  formatFirstAvailableNotice,
  isSlotPastInBusiness,
  normalizeTimeZone,
  timeInTimeZone,
  todayHasWorkingShift,
  todayInTimeZone,
  weekdayKeyFromDateValue,
} from '../src/lib/booking.js'
import { buildPage, dedupeAndSort, toPage, pageWindow } from '../src/lib/pagination.js'
import { homePathForRole, ROLES } from '../src/lib/domain.js'
import {
  buildTimeOptions,
  daysNeedingOverwrite,
  isWorkingDay,
  shiftsOverlap,
  timeValueToMinutes,
  validateScheduleCopy,
  weekdayKey,
  workingWeekdays,
} from '../src/lib/schedules.js'
import {
  findShiftsOutsideBusinessHours,
  formatBusinessHoursSummary,
  validateBusinessShifts,
} from '../src/lib/businessHours.js'
import { resolveListState, resolvePanelState } from '../src/lib/viewState.js'
import {
  PHONE_FORMAT_ERROR,
  formatPhoneDisplay,
  isValidPhone,
  normalizePhone,
  phoneHref,
  validatePhone,
} from '../src/lib/phone.js'

let checks = 0
const check = (label, fn) => {
  fn()
  checks += 1
  console.log(`  ok  ${label}`)
}
const checkAsync = async (label, fn) => {
  await fn()
  checks += 1
  console.log(`  ok  ${label}`)
}

console.log('format.js')

check('normalizeSlot añade los segundos que Jackson omite', () => {
  // LocalTime se serializa como "09:00" (sin segundos) cuando son cero.
  assert.equal(normalizeSlot('09:00'), '09:00:00')
  assert.equal(normalizeSlot('09:30:00'), '09:30:00')
  assert.equal(normalizeSlot('18:05'), '18:05:00')
  assert.equal(normalizeSlot(null), null)
})

check('buildAppointmentDateTime produce el LocalDateTime que exige el backend', () => {
  assert.equal(buildAppointmentDateTime('2026-10-15', '09:00'), '2026-10-15T09:00:00')
  assert.equal(buildAppointmentDateTime('2026-10-15', '09:30:00'), '2026-10-15T09:30:00')
})

check('slotToShortTime quita los segundos para la UI', () => {
  assert.equal(slotToShortTime('09:00:00'), '09:00')
})

check('toDateInputValue usa la fecha local (no UTC)', () => {
  // Medianoche local: con toISOString() esta fecha "retrocedería" un día.
  const date = new Date(2026, 0, 1, 0, 0, 0)
  assert.equal(toDateInputValue(date), '2026-01-01')
})

check('isSlotInPast detecta horas ya pasadas de hoy', () => {
  const today = toDateInputValue(new Date())
  const past = new Date(Date.now() - 60 * 60 * 1000)
  const pastSlot = `${String(past.getHours()).padStart(2, '0')}:${String(
    past.getMinutes(),
  ).padStart(2, '0')}`
  assert.equal(isSlotInPast(today, pastSlot), true)

  const future = new Date(Date.now() + 3 * 60 * 60 * 1000)
  const futureSlot = `${String(future.getHours()).padStart(2, '0')}:${String(
    future.getMinutes(),
  ).padStart(2, '0')}`
  // Cerca de medianoche "hoy + 3h" cae en el día siguiente, así que además
  // comprobamos con una fecha futura fija para que el test no dependa de la hora.
  const tomorrow = toDateInputValue(new Date(Date.now() + 24 * 60 * 60 * 1000))
  if (future.getDate() === new Date().getDate()) {
    assert.equal(isSlotInPast(today, futureSlot), false)
  }
  assert.equal(isSlotInPast(tomorrow, '10:00'), false)
  assert.equal(isSlotInPast('2020-01-01', '10:00'), true)
})

check('formatDate parsea sin corrimiento de zona horaria', () => {
  // El backend manda "2026-10-15T10:00:00" sin offset.
  assert.match(formatDate('2026-10-15T10:00:00', { day: '2-digit' }), /15/)
  assert.equal(formatPrice(24.5).includes('24'), true)
  assert.equal(formatDuration(45), '45 min')
  assert.equal(formatDuration(90), '1 h 30 min')
  assert.equal(formatDuration(120), '2 h')
})

console.log('pagination.js')

check('toPage lee el Page de Spring Data', () => {
  const page = toPage({
    content: [{ id: 1 }],
    number: 1,
    size: 10,
    totalElements: 25,
    totalPages: 3,
    first: false,
    last: false,
    empty: false,
    numberOfElements: 10,
  })
  assert.equal(page.totalElements, 25)
  assert.equal(page.content.length, 1)
})

check('toPage tolera respuestas sin Page', () => {
  const page = toPage(undefined)
  assert.deepEqual(page.content, [])
  assert.equal(page.totalPages, 0)
})

check('buildPage pagina en memoria la vista "Todos"', () => {
  const items = Array.from({ length: 25 }, (_, index) => ({ id: index }))
  const first = buildPage(items, 0, 10)
  assert.equal(first.content.length, 10)
  assert.equal(first.totalPages, 3)
  assert.equal(first.first, true)
  assert.equal(first.last, false)

  const last = buildPage(items, 2, 10)
  assert.equal(last.content.length, 5)
  assert.equal(last.last, true)
})

check('buildPage no deja páginas fuera de rango', () => {
  const page = buildPage([{ id: 1 }], 9, 10)
  assert.equal(page.number, 0)
  assert.equal(page.content.length, 1)
})

check('dedupeAndSort elimina ids repetidos y ordena por nombre', () => {
  const merged = dedupeAndSort([
    { id: 2, name: 'Zen' },
    { id: 1, name: 'Aura' },
    { id: 2, name: 'Zen duplicado' },
  ])
  assert.equal(merged.length, 2)
  assert.equal(merged[0].name, 'Aura')
})

check('pageWindow colapsa páginas lejanas con guiones', () => {
  assert.deepEqual(pageWindow(0, 10), [0, 1, 9])
  assert.deepEqual(pageWindow(5, 10), [0, 4, 5, 6, 9])
})

console.log('domain.js · rutas por rol')

check('homePathForRole manda a cada rol a su área (sin bucles)', () => {
  assert.equal(homePathForRole(ROLES.BUSINESS_OWNER), '/panel')
  assert.equal(homePathForRole(ROLES.CLIENT), '/mis-citas')
  assert.equal(homePathForRole(ROLES.ADMIN), '/')
  assert.equal(homePathForRole(null), '/')
})

console.log('booking.js · "hoy" en la zona del negocio')

check('normalizeTimeZone usa Europe/Madrid por defecto y acepta zonas válidas', () => {
  assert.equal(DEFAULT_TIME_ZONE, 'Europe/Madrid')
  assert.equal(normalizeTimeZone(undefined), 'Europe/Madrid')
  assert.equal(normalizeTimeZone('Zona/Inventada'), 'Europe/Madrid')
  assert.equal(normalizeTimeZone('UTC'), 'UTC')
  assert.equal(normalizeTimeZone('America/New_York'), 'America/New_York')
})

check('todayInTimeZone calcula el día en la zona del negocio, no en UTC ni en el navegador', () => {
  // 23:30 UTC en invierno ya es el día siguiente en Madrid (UTC+1).
  assert.equal(todayInTimeZone('Europe/Madrid', new Date('2026-12-18T23:30:00Z')), '2026-12-19')
  assert.equal(todayInTimeZone('Europe/Madrid', new Date('2026-12-18T22:59:00Z')), '2026-12-18')
  // 02:00 UTC todavía es el día anterior en Nueva York (UTC-5).
  assert.equal(todayInTimeZone('America/New_York', new Date('2026-12-19T02:00:00Z')), '2026-12-18')
  assert.equal(timeInTimeZone('Europe/Madrid', new Date('2026-12-18T09:05:30Z')), '10:05:30')
})

check('addDaysToDateValue y weekdayKeyFromDateValue no dependen del navegador', () => {
  assert.equal(addDaysToDateValue('2026-12-31', 1), '2027-01-01')
  assert.equal(addDaysToDateValue('2026-03-01', -1), '2026-02-28')
  assert.equal(addDaysToDateValue('no-es-fecha', 1), null)
  assert.equal(weekdayKeyFromDateValue('2026-12-21'), 'MONDAY')
  assert.equal(weekdayKeyFromDateValue('2026-12-18'), 'FRIDAY')
})

check('isSlotPastInBusiness descarta horas pasadas de hoy y cualquier día anterior', () => {
  // 10:00 en Madrid (09:00 UTC).
  const now = new Date('2026-12-18T09:00:00Z')
  assert.equal(isSlotPastInBusiness('2026-12-18', '09:55', 'Europe/Madrid', now), true)
  assert.equal(isSlotPastInBusiness('2026-12-18', '10:00', 'Europe/Madrid', now), true)
  assert.equal(isSlotPastInBusiness('2026-12-18', '10:05', 'Europe/Madrid', now), false)
  assert.equal(isSlotPastInBusiness('2026-12-17', '18:00', 'Europe/Madrid', now), true)
  assert.equal(isSlotPastInBusiness('2026-12-19', '08:00', 'Europe/Madrid', now), false)
})

check('filterFutureSlots quita solo las horas ya pasadas', () => {
  const now = new Date('2026-12-18T09:00:00Z')
  const result = filterFutureSlots(
    '2026-12-18',
    ['09:55', '10:00', '10:05:00', '10:15'],
    'Europe/Madrid',
    now,
  )
  assert.deepEqual(result, ['10:05:00', '10:15'])
})

check('buildDayOptions empieza hoy y mantiene el orden de días', () => {
  const options = buildDayOptions('2026-12-18', 3)
  assert.deepEqual(
    options.map((option) => option.value),
    ['2026-12-18', '2026-12-19', '2026-12-20'],
  )
  assert.deepEqual(
    options.map((option) => option.weekday),
    ['FRIDAY', 'SATURDAY', 'SUNDAY'],
  )
  assert.equal(options[0].isToday, true)
  assert.equal(options[1].isToday, false)
})

check('formatFirstAvailableNotice distingue día sin turno de horas ya pasadas', () => {
  assert.equal(
    formatFirstAvailableNotice('2026-12-19', '09:00', '2026-12-18', true),
    'Hoy ya no quedan horas. Primer hueco: mañana a las 09:00.',
  )
  assert.equal(
    formatFirstAvailableNotice('2026-12-19', '09:00', '2026-12-18', false),
    'Hoy no hay horas disponibles. Primer hueco: mañana a las 09:00.',
  )
  const later = formatFirstAvailableNotice('2026-12-21', '16:30', '2026-12-18', true)
  assert.match(later, /^Hoy ya no quedan horas\. Primer hueco: el .* a las 16:30\.$/)
  const laterNoShift = formatFirstAvailableNotice('2026-12-21', '16:30', '2026-12-18', false)
  assert.match(laterNoShift, /^Hoy no hay horas disponibles\. Primer hueco: el .* a las 16:30\.$/)
})

check('todayHasWorkingShift solo confirma turno con horario conocido', () => {
  // 2026-12-18 es viernes.
  assert.equal(todayHasWorkingShift('2026-12-18', new Set(['FRIDAY'])), true)
  assert.equal(todayHasWorkingShift('2026-12-18', new Set(['MONDAY'])), false)
  assert.equal(todayHasWorkingShift('2026-12-18', null), false)
  assert.equal(todayHasWorkingShift('2026-12-18', new Set()), false)
})

await checkAsync('findFirstAvailableDate nunca consulta días pasados ni sin turno', async () => {
  const calls = []
  const result = await findFirstAvailableDate({
    startDate: '2026-12-17',
    today: '2026-12-18',
    maxDays: 6,
    workingDays: new Set(['MONDAY', 'TUESDAY']),
    fetchSlots: async (date) => {
      calls.push(date)
      return date === '2026-12-22' ? ['09:00'] : []
    },
  })
  assert.equal(result.date, '2026-12-22')
  assert.deepEqual(result.slots, ['09:00'])
  // 17 (pasado) y 18/19/20 (sin turno) se saltan sin pedir disponibilidad.
  assert.deepEqual(calls, ['2026-12-21', '2026-12-22'])
})

await checkAsync('findFirstAvailableDate devuelve null si no hay huecos en el rango', async () => {
  const result = await findFirstAvailableDate({
    startDate: '2026-12-18',
    today: '2026-12-18',
    maxDays: 2,
    fetchSlots: async () => [],
  })
  assert.equal(result, null)
})

console.log('schedules.js · días con turno')

check('weekdayKey traduce el día local al enum del backend', () => {
  // 2026-10-12 es lunes; 2026-10-18 es domingo.
  assert.equal(weekdayKey(new Date(2026, 9, 12)), 'MONDAY')
  assert.equal(weekdayKey(new Date(2026, 9, 18)), 'SUNDAY')
})

check('workingWeekdays reúne los días con algún turno', () => {
  const days = workingWeekdays([
    { dayOfWeek: 'MONDAY' },
    { dayOfWeek: 'WEDNESDAY' },
    { dayOfWeek: 'MONDAY' },
  ])
  assert.deepEqual([...days].sort(), ['MONDAY', 'WEDNESDAY'])
})

check('isWorkingDay no atenúa nada cuando no hay horario conocido', () => {
  assert.equal(isWorkingDay(new Date(2026, 9, 12), null), true)
  assert.equal(isWorkingDay(new Date(2026, 9, 12), new Set()), true)
})

check('isWorkingDay marca como no disponible un día sin turno', () => {
  const days = workingWeekdays([{ dayOfWeek: 'MONDAY' }])
  assert.equal(isWorkingDay(new Date(2026, 9, 12), days), true)
  assert.equal(isWorkingDay(new Date(2026, 9, 13), days), false)
})

check('buildTimeOptions genera tramos de 15 minutos de 00:00 a 23:45', () => {
  const options = buildTimeOptions()
  assert.equal(options.length, 96)
  assert.equal(options[0], '00:00')
  assert.equal(options[36], '09:00')
  assert.equal(options[95], '23:45')
  assert.equal(buildTimeOptions(5).length, 288)
})

check('timeValueToMinutes y shiftsOverlap detectan turnos solapados o contiguos', () => {
  assert.equal(timeValueToMinutes('09:15:00'), 555)
  assert.equal(timeValueToMinutes('24:00'), null)
  assert.equal(timeValueToMinutes(''), null)
  assert.equal(shiftsOverlap('09:00', '14:00', '13:45', '20:00'), true)
  assert.equal(shiftsOverlap('09:00', '14:00', '10:00', '11:00'), true)
  // Contiguos (uno termina justo cuando empieza el otro) no se solapan.
  assert.equal(shiftsOverlap('09:00', '14:00', '14:00', '20:00'), false)
  assert.equal(shiftsOverlap('16:00', '20:00', '09:00', '14:00'), false)
})

check('validateScheduleCopy exige origen con turnos y destinos validos', () => {
  const schedules = [
    { dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '14:00' },
    { dayOfWeek: 'WEDNESDAY', startTime: '09:00', endTime: '14:00' },
  ]
  assert.equal(
    validateScheduleCopy({
      sourceDay: 'MONDAY',
      targetDays: ['TUESDAY', 'FRIDAY'],
      schedules,
    }),
    null,
  )
  assert.match(
    validateScheduleCopy({ sourceDay: 'TUESDAY', targetDays: ['FRIDAY'], schedules }),
    /no tiene turnos/,
  )
  assert.match(
    validateScheduleCopy({ sourceDay: 'MONDAY', targetDays: [], schedules }),
    /al menos un d/,
  )
  assert.match(
    validateScheduleCopy({ sourceDay: 'MONDAY', targetDays: ['MONDAY'], schedules }),
    /no puede ser tambi/,
  )
})

check('daysNeedingOverwrite detecta solo destinos con turnos existentes', () => {
  const schedules = [
    { dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '14:00' },
    { dayOfWeek: 'WEDNESDAY', startTime: '16:00', endTime: '20:00' },
  ]
  assert.deepEqual(daysNeedingOverwrite(['TUESDAY', 'WEDNESDAY', 'FRIDAY'], schedules), [
    'WEDNESDAY',
  ])
  assert.deepEqual(daysNeedingOverwrite(['TUESDAY'], schedules), [])
})

console.log('businessHours.js · horario de apertura informativo')

check('validateBusinessShifts acepta horario partido sin solapes y rechaza solapes/rangos', () => {
  assert.equal(
    validateBusinessShifts([
      { dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '14:00' },
      { dayOfWeek: 'MONDAY', startTime: '16:00', endTime: '20:00' },
    ]),
    null,
  )
  assert.match(
    validateBusinessShifts([
      { dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '14:00' },
      { dayOfWeek: 'MONDAY', startTime: '13:00', endTime: '18:00' },
    ]),
    /solapan/,
  )
  assert.match(
    validateBusinessShifts([{ dayOfWeek: 'MONDAY', startTime: '14:00', endTime: '14:00' }]),
    /posterior/,
  )
})

check('formatBusinessHoursSummary usa los turnos y cae al texto legado si no hay', () => {
  assert.equal(formatBusinessHoursSummary([], '09:00-18:00'), '09:00-18:00')
  const summary = formatBusinessHoursSummary(
    [
      { dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '14:00' },
      { dayOfWeek: 'MONDAY', startTime: '16:00', endTime: '20:00' },
      { dayOfWeek: 'TUESDAY', startTime: '09:00', endTime: '14:00' },
      { dayOfWeek: 'TUESDAY', startTime: '16:00', endTime: '20:00' },
    ],
    'texto legado',
  )
  assert.match(summary, /Lun-Mar 09:00-14:00, 16:00-20:00/)
})

check('findShiftsOutsideBusinessHours avisa solo de turnos fuera de apertura', () => {
  const businessShifts = [
    { dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '14:00' },
    { dayOfWeek: 'MONDAY', startTime: '16:00', endTime: '20:00' },
  ]
  const outside = findShiftsOutsideBusinessHours(businessShifts, [
    {
      employeeId: 1,
      employeeName: 'Ana',
      schedules: [
        { dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '13:00' },
        { dayOfWeek: 'MONDAY', startTime: '15:00', endTime: '19:00' },
        { dayOfWeek: 'TUESDAY', startTime: '09:00', endTime: '12:00' },
      ],
    },
  ])
  assert.equal(outside.length, 2)
  assert.equal(outside[0].employeeName, 'Ana')
})

console.log('viewState.js · estados de carga')

check('resolveListState nunca mezcla error con vacío', () => {
  assert.equal(resolveListState({ loading: true, error: false, count: 0 }), 'loading')
  assert.equal(resolveListState({ loading: true, error: true, count: 3 }), 'loading')
  assert.equal(resolveListState({ loading: false, error: true, count: 0 }), 'error')
  assert.equal(resolveListState({ loading: false, error: false, count: 0 }), 'empty')
  assert.equal(resolveListState({ loading: false, error: false, count: 3 }), 'data')
})

check('resolvePanelState bloquea el panel hasta resolver carga y error', () => {
  assert.equal(resolvePanelState({ loading: true, error: false }), 'loading')
  assert.equal(resolvePanelState({ loading: true, error: true }), 'loading')
  assert.equal(resolvePanelState({ loading: false, error: true }), 'error')
  assert.equal(resolvePanelState({ loading: false, error: false }), 'ready')
})

console.log('phone.js')

check('normalizePhone acepta españoles con o sin prefijo y tolera separadores', () => {
  assert.equal(normalizePhone('600 123 456'), '+34600123456')
  assert.equal(normalizePhone('600-123-456'), '+34600123456')
  assert.equal(normalizePhone('600.123.456'), '+34600123456')
  assert.equal(normalizePhone('+34 600 123 456'), '+34600123456')
  assert.equal(normalizePhone('0034 600 123 456'), '+34600123456')
  assert.equal(normalizePhone('711223344'), '+34711223344')
  assert.equal(normalizePhone('812345678'), '+34812345678')
  assert.equal(normalizePhone('912345678'), '+34912345678')
})

check('normalizePhone acepta internacionales de 8 a 15 dígitos y rechaza el resto', () => {
  assert.equal(normalizePhone('+1 555-0100'), '+15550100')
  assert.equal(normalizePhone('+44 20.7946.0958'), '+442079460958')
  assert.equal(normalizePhone('+123456789012345'), '+123456789012345')
  for (const invalid of [
    '60012345a',
    '+1 555 CALL',
    '600/123/456',
    '(600) 123 456',
    '60012345',
    '6001234567',
    '123456789',
    '+1234567',
    '+1234567890123456',
    '0044 20 7946 0958',
    '0034 600 123',
  ]) {
    assert.equal(normalizePhone(invalid), null, `debe rechazar ${invalid}`)
    assert.equal(isValidPhone(invalid), false)
  }
})

check('validatePhone devuelve mensajes claros en español', () => {
  assert.equal(validatePhone('600 123 456'), null)
  assert.equal(validatePhone('+44 20 7946 0958'), null)
  assert.equal(validatePhone('   '), 'Escribe un teléfono de contacto.')
  assert.equal(validatePhone('', 'Escribe el teléfono del cliente.'), 'Escribe el teléfono del cliente.')
  assert.equal(validatePhone('600 CALL 456'), PHONE_FORMAT_ERROR)
})

check('formatPhoneDisplay da formato legible y conserva teléfonos antiguos inválidos', () => {
  assert.equal(formatPhoneDisplay('+34600123456'), '+34 600 123 456')
  assert.equal(formatPhoneDisplay('600123456'), '+34 600 123 456')
  assert.equal(formatPhoneDisplay('+34600123456'), '+34 600 123 456')
  assert.equal(formatPhoneDisplay('+442079460958'), '+442079460958')
  assert.equal(formatPhoneDisplay('600 ABC 111'), '600 ABC 111')
  assert.equal(formatPhoneDisplay(null), '')
  assert.equal(phoneHref('600 123 456'), '+34600123456')
  assert.equal(phoneHref('600 ABC 111'), '600 ABC 111')
})

console.log(`\n${checks} comprobaciones correctas.`)
