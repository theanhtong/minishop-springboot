import type { Product } from '../api.ts'

const FEW = 5

export default function StockInfo({ product: { stock, soldCount } }: { product: Product }) {
  let label = `${stock} in stock`
  let color = 'bg-emerald-100 text-emerald-800'
  if (stock === 0) {
    label = 'Out of stock'
    color = 'bg-red-100 text-red-700'
  } else if (stock <= FEW) {
    label = `Only ${stock} left`
    color = 'bg-amber-100 text-amber-800'
  }
  return (
    <span className="flex flex-wrap items-center gap-2 text-sm">
      <span className={`rounded-full px-2.5 py-0.5 ${color}`}>{label}</span>
      {soldCount > 0 && <span className="text-slate-500">{soldCount} sold</span>}
    </span>
  )
}
