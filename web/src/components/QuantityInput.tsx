import { Minus, Plus } from 'lucide-react'

interface Props {
  label: string
  value: number
  max: number
  disabled?: boolean
  onChange: (value: number) => void
}

const BUTTON = 'cursor-pointer p-2 hover:bg-emerald-50 disabled:cursor-default disabled:opacity-40'

export default function QuantityInput({ label, value, max, disabled, onChange }: Props) {
  return (
    <div role="group" aria-label={label} className="inline-flex items-center rounded-md border border-slate-300">
      <button
        type="button"
        aria-label="Less"
        className={BUTTON}
        disabled={disabled || value <= 1}
        onClick={() => onChange(value - 1)}
      >
        <Minus size={14} />
      </button>
      <span className="min-w-8 text-center">{value}</span>
      <button
        type="button"
        aria-label="More"
        className={BUTTON}
        disabled={disabled || value >= max}
        onClick={() => onChange(value + 1)}
      >
        <Plus size={14} />
      </button>
    </div>
  )
}
