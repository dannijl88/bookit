import {
  Brush,
  Feather,
  Hand,
  HandHeart,
  HeartPulse,
  Laser,
  MirrorRound,
} from 'lucide-react'
import {
  IconBath,
  IconBone,
  IconBottle,
  IconCurling,
  IconFlower,
  IconFootsteps,
  IconLeaf,
  IconMoustache,
  IconPerfume,
  IconRazorElectric,
  IconScissors,
  IconSparkle,
  IconSparkles,
  IconStretching,
  IconYoga,
} from '@tabler/icons-react'
import { CATEGORIES } from '../lib/domain'

const ACTUAL = {
  Peluquería: { name: 'Scissors', library: 'lucide-react' },
  Barbería: { name: 'IconRazor', library: '@tabler/icons-react' },
  Spa: { name: 'Flower2', library: 'lucide-react' },
  Estética: { name: 'Sparkles', library: 'lucide-react' },
  Masajes: { name: 'IconMassage', library: '@tabler/icons-react' },
  'Manicura y pedicura': { name: 'NailPolishIcon', library: 'SVG propio' },
  Depilación: { name: 'SmoothLegIcon', library: 'SVG propio' },
  Fisioterapia: { name: 'IconPhysiotherapist', library: '@tabler/icons-react' },
}

function WaxSpatulaIcon(props) {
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
      <path d="M4 20l9-9" />
      <path d="M12.5 11.5l3.6-3.6a1.8 1.8 0 0 1 2.5 0l.5.5a1.8 1.8 0 0 1 0 2.5L15.5 14.5l-3-3Z" />
      <path d="M18.5 15.5c.9 1 1.4 1.8 1.4 2.5a1.4 1.4 0 0 1-2.8 0c0-.7.5-1.5 1.4-2.5Z" />
      <path d="M6 4l.5 1.3L7.8 5.8l-1.3.5L6 7.6l-.5-1.3-1.3-.5 1.3-.5z" />
    </svg>
  )
}

const CANDIDATES = {
  Peluquería: [
    { name: 'IconScissors', library: '@tabler/icons-react', Icon: IconScissors },
    { name: 'IconCurling', library: '@tabler/icons-react', Icon: IconCurling },
    { name: 'MirrorRound', library: 'lucide-react', Icon: MirrorRound },
  ],
  Barbería: [
    { name: 'IconRazorElectric', library: '@tabler/icons-react', Icon: IconRazorElectric },
    { name: 'IconMoustache', library: '@tabler/icons-react', Icon: IconMoustache },
    { name: 'Brush', library: 'lucide-react', Icon: Brush },
  ],
  Spa: [
    { name: 'IconFlower', library: '@tabler/icons-react', Icon: IconFlower },
    { name: 'IconBath', library: '@tabler/icons-react', Icon: IconBath },
    { name: 'IconLeaf', library: '@tabler/icons-react', Icon: IconLeaf },
  ],
  Estética: [
    { name: 'IconSparkles', library: '@tabler/icons-react', Icon: IconSparkles },
    { name: 'IconSparkle', library: '@tabler/icons-react', Icon: IconSparkle },
    { name: 'IconPerfume', library: '@tabler/icons-react', Icon: IconPerfume },
  ],
  Masajes: [
    { name: 'HandHeart', library: 'lucide-react', Icon: HandHeart },
    { name: 'IconStretching', library: '@tabler/icons-react', Icon: IconStretching },
    { name: 'IconYoga', library: '@tabler/icons-react', Icon: IconYoga },
  ],
  'Manicura y pedicura': [
    { name: 'Hand', library: 'lucide-react', Icon: Hand },
    { name: 'IconFootsteps', library: '@tabler/icons-react', Icon: IconFootsteps },
    { name: 'IconBottle', library: '@tabler/icons-react', Icon: IconBottle },
  ],
  Depilación: [
    { name: 'Laser', library: 'lucide-react', Icon: Laser },
    { name: 'Feather', library: 'lucide-react', Icon: Feather },
    { name: 'WaxSpatulaIcon', library: 'SVG propio', Icon: WaxSpatulaIcon },
  ],
  Fisioterapia: [
    { name: 'IconStretching', library: '@tabler/icons-react', Icon: IconStretching },
    { name: 'HeartPulse', library: 'lucide-react', Icon: HeartPulse },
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
  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6 lg:px-8">
      <header>
        <p className="text-sm font-semibold text-brand-700">Página temporal</p>
        <h1 className="mt-1 text-2xl font-extrabold tracking-tight text-slate-900 sm:text-3xl">
          Prueba de iconos de categoría
        </h1>
        <p className="mt-2 max-w-2xl text-sm text-slate-500">
          Compara el icono actual (definitivo mientras no elijas otro) con tres
          candidatos por categoría. Esta página no está enlazada desde ningún
          sitio de la app.
        </p>
      </header>

      <div className="mt-8 space-y-6">
        {CATEGORIES.map((category) => {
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
