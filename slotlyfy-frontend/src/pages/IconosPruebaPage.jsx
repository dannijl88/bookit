import { Eye, Footprints, PerfumeBottle } from 'lucide-react'
import {
  IconBath,
  IconBone,
  IconBrush,
  IconCandle,
  IconCut,
  IconDroplets,
  IconHandFinger,
  IconMoustache,
  IconRazorElectric,
  IconStretching,
  IconYoga,
} from '@tabler/icons-react'
import { CATEGORIES } from '../lib/domain'

const REVIEW_CATEGORIES = [
  'Barbería',
  'Spa',
  'Estética',
  'Manicura y pedicura',
  'Fisioterapia',
]

const ACTUAL = {
  Barbería: { name: 'BarberPoleIcon', library: 'SVG propio' },
  Spa: { name: 'LotusIcon', library: 'SVG propio' },
  Estética: { name: 'MirrorRound', library: 'lucide-react' },
  'Manicura y pedicura': { name: 'ManicureIcon', library: 'SVG propio' },
  Fisioterapia: { name: 'IconStretching2', library: '@tabler/icons-react' },
}

function NailPolishBottleIcon(props) {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      width="24"
      height="24"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={1.75}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      {...props}
    >
      <rect x="10" y="2.5" width="4" height="7.5" rx="1.5" />
      <path d="M9.5 10h5" />
      <rect x="7.5" y="10" width="9" height="10.5" rx="2" />
      <path d="M10 14.5c1-.6 2.3-.6 3.3 0" />
    </svg>
  )
}

const CANDIDATES = {
  Barbería: [
    { name: 'IconRazorElectric', library: '@tabler/icons-react', Icon: IconRazorElectric },
    { name: 'IconMoustache', library: '@tabler/icons-react', Icon: IconMoustache },
    { name: 'IconCut', library: '@tabler/icons-react', Icon: IconCut },
  ],
  Spa: [
    { name: 'IconCandle', library: '@tabler/icons-react', Icon: IconCandle },
    { name: 'IconDroplets', library: '@tabler/icons-react', Icon: IconDroplets },
    { name: 'IconBath', library: '@tabler/icons-react', Icon: IconBath },
  ],
  Estética: [
    { name: 'Eye', library: 'lucide-react', Icon: Eye },
    { name: 'IconBrush', library: '@tabler/icons-react', Icon: IconBrush },
    { name: 'PerfumeBottle', library: 'lucide-react', Icon: PerfumeBottle },
  ],
  'Manicura y pedicura': [
    { name: 'NailPolishBottleIcon', library: 'SVG propio', Icon: NailPolishBottleIcon },
    { name: 'Footprints', library: 'lucide-react', Icon: Footprints },
    { name: 'IconHandFinger', library: '@tabler/icons-react', Icon: IconHandFinger },
  ],
  Fisioterapia: [
    { name: 'IconStretching', library: '@tabler/icons-react', Icon: IconStretching },
    { name: 'IconYoga', library: '@tabler/icons-react', Icon: IconYoga },
    { name: 'IconBone', library: '@tabler/icons-react', Icon: IconBone },
  ],
}

function IconOption({ category, Icon, name, library, isActual = false }) {
  return (
    <div
      className={`rounded-xl border p-4 text-center ${
        isActual
          ? 'border-brand-500 bg-brand-50/40 ring-1 ring-brand-500'
          : 'border-slate-200'
      }`}
    >
      <div
        className={`mx-auto flex h-16 w-16 items-center justify-center rounded-2xl bg-gradient-to-br ${category.tint}`}
      >
        <Icon
          className={`h-8 w-8 ${category.iconClass}`}
          strokeWidth={1.75}
          aria-hidden="true"
        />
      </div>
      <p
        className={`mt-3 text-[11px] font-bold uppercase tracking-wide ${
          isActual ? 'text-brand-700' : 'text-slate-400'
        }`}
      >
        {isActual ? 'Actual' : 'Candidato'}
      </p>
      <p className="mt-1 text-sm font-semibold text-slate-900">{name}</p>
      <p className="mt-0.5 text-xs text-slate-500">{library}</p>
    </div>
  )
}

export default function IconosPruebaPage() {
  const categories = CATEGORIES.filter((category) =>
    REVIEW_CATEGORIES.includes(category.value),
  )

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6 lg:px-8">
      <header>
        <p className="text-sm font-semibold text-brand-700">Página temporal</p>
        <h1 className="mt-1 text-2xl font-extrabold tracking-tight text-slate-900 sm:text-3xl">
          Prueba de iconos de categoría
        </h1>
        <p className="mt-2 max-w-2xl text-sm text-slate-500">
          Compara el icono actual (definitivo mientras no elijas otro) con tres
          candidatos nuevos para las cinco categorías en revisión. Peluquería,
          Masajes y Depilación se mantienen. Esta página no está enlazada desde
          ningún sitio de la app.
        </p>
      </header>

      <div className="mt-8 space-y-6">
        {categories.map((category) => {
          const actual = ACTUAL[category.value]
          return (
            <section
              key={category.value}
              className="rounded-2xl border border-slate-200 bg-white p-5 shadow-card"
            >
              <h2 className="text-lg font-bold tracking-tight text-slate-900">
                {category.value}
              </h2>
              <div className="mt-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <IconOption
                  category={category}
                  Icon={category.Icon}
                  name={actual.name}
                  library={actual.library}
                  isActual
                />
                {CANDIDATES[category.value].map((candidate) => (
                  <IconOption
                    key={candidate.name}
                    category={category}
                    Icon={candidate.Icon}
                    name={candidate.name}
                    library={candidate.library}
                  />
                ))}
              </div>
            </section>
          )
        })}
      </div>
    </div>
  )
}
