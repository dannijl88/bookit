/**
 * Iconos de categoría propios para servicios que no tienen un icono adecuado
 * en lucide-react ni en @tabler/icons-react.
 *
 * Comparten el mismo estilo de trazo que el resto de iconos de la app:
 * viewBox 24x24, trazo 1.75, extremos y uniones redondeados y color heredado.
 *
 * Se usa createElement en lugar de JSX para que domain.js pueda importarse
 * directamente en Node durante `npm run verify:logic`.
 */
import { createElement } from 'react'

function SvgIcon({ className, strokeWidth = 1.75, children, ...props }) {
  return createElement(
    'svg',
    {
      xmlns: 'http://www.w3.org/2000/svg',
      width: 24,
      height: 24,
      viewBox: '0 0 24 24',
      fill: 'none',
      stroke: 'currentColor',
      strokeWidth,
      strokeLinecap: 'round',
      strokeLinejoin: 'round',
      className,
      'aria-hidden': 'true',
      ...props,
    },
    children,
  )
}

/** Flor de loto para Spa. */
export function LotusIcon(props) {
  return createElement(
    SvgIcon,
    props,
    createElement('path', {
      d: 'M12 4c1.7 1.8 2.6 3.8 2.6 5.8 0 1.8-1.1 3.2-2.6 4.1-1.5-.9-2.6-2.3-2.6-4.1C9.4 7.8 10.3 5.8 12 4Z',
    }),
    createElement('path', {
      d: 'M6.2 8.3c1.8.2 3.2.9 4.2 2 1 1.1 1.5 2.4 1.6 4-1.7-.2-3.1-.8-4.2-1.9-1.1-1.1-1.7-2.5-1.6-4.1Z',
    }),
    createElement('path', {
      d: 'M17.8 8.3c-1.8.2-3.2.9-4.2 2-1 1.1-1.5 2.4-1.6 4 1.7-.2 3.1-.8 4.2-1.9 1.1-1.1 1.7-2.5 1.6-4.1Z',
    }),
    createElement('path', {
      d: 'M3.5 13.6c1.8 0 3.3.5 4.5 1.4 1 .8 1.8 1.9 2.4 3.2-1.8.1-3.4-.3-4.6-1.2-1.2-.9-2-2-2.3-3.4Z',
    }),
    createElement('path', {
      d: 'M20.5 13.6c-1.8 0-3.3.5-4.5 1.4-1 .8-1.8 1.9-2.4 3.2 1.8.1 3.4-.3 4.6-1.2 1.2-.9 2-2 2.3-3.4Z',
    }),
    createElement('path', {
      d: 'M6.5 19.5c1.7.8 3.5 1.2 5.5 1.2s3.8-.4 5.5-1.2',
    }),
  )
}

/** Mano con uñas pintadas para Manicura y pedicura. */
export function ManicureIcon(props) {
  return createElement(
    SvgIcon,
    props,
    createElement('path', { d: 'M7 12V6.5a1.5 1.5 0 0 1 3 0V10' }),
    createElement('path', { d: 'M10 10V4.5a1.5 1.5 0 0 1 3 0V10' }),
    createElement('path', { d: 'M13 10V5.5a1.5 1.5 0 0 1 3 0V11' }),
    createElement('path', {
      d: 'M16 11V8a1.5 1.5 0 0 1 3 0v5a8 8 0 0 1-8 8h-1.5c-2 0-3.5-.8-4.8-2.2l-3-3a1.6 1.6 0 0 1 2.3-2.3L7 16',
    }),
    createElement('path', { d: 'M7.9 5.7h1.2' }),
    createElement('path', { d: 'M10.9 3.7h1.2' }),
    createElement('path', { d: 'M13.9 4.7h1.2' }),
    createElement('path', { d: 'M16.9 7.7h1.2' }),
  )
}

/** Poste de barbero para Barbería. */
export function BarberPoleIcon(props) {
  return createElement(
    SvgIcon,
    props,
    createElement('path', { d: 'M9 5h6v14H9z' }),
    createElement('path', { d: 'M8 3h8' }),
    createElement('path', { d: 'M8 21h8' }),
    createElement('path', { d: 'M9 6.5l6 3.5' }),
    createElement('path', { d: 'M9 11l6 3.5' }),
    createElement('path', { d: 'M9 15.5l6 3.5' }),
  )
}

/** Pierna con destello para Depilación (piel suave tras la depilación). */
export function SmoothLegIcon(props) {
  return createElement(
    SvgIcon,
    props,
    createElement('path', {
      d: 'M8.5 3h2c1.4 0 2.5 1.1 2.5 2.5 0 1.2-.5 2.3-.8 3.4-.3 1-.5 2.1-.5 3.1v3.5c0 1.5.4 2.9 1.1 4.2l.5.8c.4.6 1.1 1 1.8 1.1l2.4.4c.8.1 1.5.8 1.5 1.7v.3H8.5C7.1 22 6 20.9 6 19.5c0-1 .4-2 1.1-2.8.8-1.1 1.4-2.5 1.4-3.9v-3.3c0-1.5-.4-2.9-1.2-4.1C6.6 4.6 6.2 4 6.2 3.7 6.2 3.3 7.7 3 8.5 3Z',
    }),
    createElement('path', {
      d: 'M18.5 3.5l.5 1.3 1.3.5-1.3.5-.5 1.3-.5-1.3-1.3-.5 1.3-.5z',
    }),
  )
}
