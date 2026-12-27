import type { Order, OrderStatus, ShipmentStatus } from '../api.ts'

const GRAY = 'bg-slate-100 text-slate-600'
const YELLOW = 'bg-amber-100 text-amber-800'
const BLUE = 'bg-sky-100 text-sky-800'
const GREEN = 'bg-emerald-100 text-emerald-800'

const LABELS: Record<OrderStatus | ShipmentStatus, [string, string]> = {
  PENDING: ['Not paid', YELLOW],
  PAID: ['Paid', GREEN],
  CANCELLED: ['Cancelled', GRAY],
  PREPARING: ['Preparing', YELLOW],
  SHIPPING: ['On the way', BLUE],
  DELIVERED: ['Delivered', GREEN],
  RETURNING: ['Coming back', YELLOW],
  RETURNED: ['Returned', GRAY],
}

export default function StatusBadge({ status }: { status: OrderStatus | ShipmentStatus }) {
  const [label, color] = LABELS[status]
  return <span className={`rounded-full px-2.5 py-0.5 text-sm whitespace-nowrap ${color}`}>{label}</span>
}

export function OrderBadges({ order }: { order: Order }) {
  // A cancelled order and its cancelled shipment would show the same word twice.
  const showShipment = order.shipment && order.shipment.status !== 'CANCELLED'
  return (
    <span className="flex flex-wrap gap-2">
      <StatusBadge status={order.status} />
      {showShipment && <StatusBadge status={order.shipment!.status} />}
    </span>
  )
}
