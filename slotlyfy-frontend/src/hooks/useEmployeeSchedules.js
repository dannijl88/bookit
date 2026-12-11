import { useMemo } from 'react'
import { ownerApi } from '../api'
import useAsync from './useAsync'
import { workingWeekdays } from '../lib/schedules'

/**
 * Turnos semanales de un empleado para atenuar en el selector los días sin
 * turno. Si la petición falla o no hay datos, `hasSchedules` queda en false y
 * los llamadores mantienen el comportamiento anterior (no se desactiva nada).
 */
export default function useEmployeeSchedules(employeeId, { immediate = true } = {}) {
  const request = useAsync(
    () => (employeeId ? ownerApi.getEmployeeSchedules(employeeId) : Promise.resolve([])),
    [employeeId],
    { immediate: immediate && Boolean(employeeId) },
  )

  const schedules = useMemo(
    () => (Array.isArray(request.data) ? request.data : []),
    [request.data],
  )
  const workingDays = useMemo(() => workingWeekdays(schedules), [schedules])

  return {
    ...request,
    schedules,
    workingDays,
    hasSchedules: schedules.length > 0,
  }
}
