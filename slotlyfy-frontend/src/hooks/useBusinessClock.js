import { useEffect, useState } from 'react'
import { normalizeTimeZone, todayInTimeZone } from '../lib/booking'

/**
 * Reloj de la zona horaria del negocio. Se actualiza periódicamente y al
 * recuperar el foco/visibilidad para detectar cambios de hora y de día aunque
 * el modal siga abierto.
 */
export default function useBusinessClock(timeZone, { enabled = true } = {}) {
  const zone = normalizeTimeZone(timeZone)
  const [clock, setClock] = useState(() => ({
    now: new Date(),
    today: todayInTimeZone(zone),
  }))

  useEffect(() => {
    const update = () => {
      const now = new Date()
      setClock({
        now,
        today: todayInTimeZone(zone, now),
      })
    }

    update()
    if (!enabled) return undefined

    const timer = window.setInterval(update, 30000)
    const onVisibility = () => {
      if (!document.hidden) update()
    }
    document.addEventListener('visibilitychange', onVisibility)
    window.addEventListener('focus', update)
    return () => {
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', onVisibility)
      window.removeEventListener('focus', update)
    }
  }, [zone, enabled])

  return { ...clock, timeZone: zone }
}
