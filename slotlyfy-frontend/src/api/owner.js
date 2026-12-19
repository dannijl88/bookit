import { http } from '../lib/api'

/* ----------------------------- empleados --------------------------------- */

export async function createEmployee({ businessId, name }) {
  const { data } = await http.post('/api/employees', { name }, { params: { businessId } })
  return data
}

export async function setEmployeeActive(employeeId, active) {
  const suffix = active ? 'activate' : 'deactivate'
  const { data } = await http.patch(`/api/employees/${employeeId}/${suffix}`)
  return data
}

/* ------------------------------ horarios --------------------------------- */

/**
 * GET /api/schedules/employee/{employeeId} -> lista de turnos semanales.
 * Ojo: el endpoint de creación es /api/schedules (no anidado) y el id del
 * empleado va como query param, no en el body.
 */
export async function getEmployeeSchedules(employeeId) {
  const { data } = await http.get(`/api/schedules/employee/${employeeId}`)
  return Array.isArray(data) ? data : []
}

export async function createSchedule({ employeeId, dayOfWeek, startTime, endTime }) {
  const { data } = await http.post(
    '/api/schedules',
    { dayOfWeek, startTime, endTime },
    { params: { employeeId } },
  )
  return data
}

export async function deleteSchedule(scheduleId) {
  await http.delete(`/api/schedules/${scheduleId}`)
}

/**
 * POST /api/schedules/copy?employeeId= -> copia el dia origen a todos los dias
 * destino de una sola vez. `overwrite` confirma sustituir destinos con turnos.
 */
export async function copyScheduleDay({ employeeId, sourceDay, targetDays, overwrite = false }) {
  const { data } = await http.post(
    '/api/schedules/copy',
    { sourceDay, targetDays, overwrite: Boolean(overwrite) },
    { params: { employeeId } },
  )
  return Array.isArray(data) ? data : []
}

/* ------------------------------ servicios -------------------------------- */

/** POST /api/services?businessId= (id por query param). */
/** POST /api/services?businessId= (id por query param). */
export async function createService({
  businessId,
  name,
  description,
  price,
  duration,
  employeeIds,
}) {
  const { data } = await http.post(
    '/api/services',
    { name, description, price, duration, ...(employeeIds ? { employeeIds } : {}) },
    { params: { businessId } },
  )
  return data
}

export async function updateService(serviceId, { name, description, price, duration, employeeIds }) {
  const { data } = await http.patch(`/api/services/${serviceId}`, {
    name,
    description,
    price,
    duration,
    ...(employeeIds ? { employeeIds } : {}),
  })
  return data
}

export async function setServiceActive(serviceId, active) {
  const suffix = active ? 'activate' : 'deactivate'
  const { data } = await http.patch(`/api/services/${serviceId}/${suffix}`)
  return data
}

/* ------------------------------- bloqueos -------------------------------- */

/** GET /api/time-off/employee/{employeeId} -> bloqueos del empleado. */
export async function getEmployeeTimeOffs(employeeId) {
  const { data } = await http.get(`/api/time-off/employee/${employeeId}`)
  return Array.isArray(data) ? data : []
}

/**
 * POST /api/time-off?employeeId= → { timeOff, conflicts }.
 * `conflicts` son las citas activas que caen dentro del rango; no se cancela
 * ninguna automáticamente.
 */
export async function createTimeOff({ employeeId, startDatetime, endDatetime, reason }) {
  const { data } = await http.post(
    '/api/time-off',
    { startDatetime, endDatetime, reason: reason || null },
    { params: { employeeId } },
  )
  return {
    timeOff: data?.timeOff || null,
    conflicts: Array.isArray(data?.conflicts) ? data.conflicts : [],
  }
}

export async function deleteTimeOff(timeOffId) {
  await http.delete(`/api/time-off/${timeOffId}`)
}
