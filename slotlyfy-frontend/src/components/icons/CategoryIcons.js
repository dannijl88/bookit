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

/** Frasco de esmalte de uñas para Manicura y pedicura. */
export function NailPolishIcon(props) {
  return createElement(
    SvgIcon,
    props,
    createElement('rect', { x: 9.5, y: 2.5, width: 5, height: 6, rx: 1 }),
    createElement('rect', { x: 7, y: 8.5, width: 10, height: 12.5, rx: 2.5 }),
    createElement('path', {
      d: 'M8.5 13.5c1.2-.8 2.3-.8 3.5 0s2.3.8 3.5 0',
    }),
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
