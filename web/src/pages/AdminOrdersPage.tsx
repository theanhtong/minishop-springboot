import { Ban, PackageCheck, PackageX, RefreshCw, Truck, Undo2, type LucideIcon } from 'lucide-react'
import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import {
  getAllOrders,
  moveOrder,
  receiveReturn,
  type AdminAction,
  type AdminOrder,
  type Order,
  type Page,
} from '../api.ts'
import ActionButton from '../components/ActionButton.tsx'
import Button from '../components/Button.tsx'
import Card from '../components/Card.tsx'
import Modal from '../components/Modal.tsx'
import Pager from '../components/Pager.tsx'
import { OrderBadges } from '../components/StatusBadge.tsx'
import Table from '../components/Table.tsx'
import { showError } from '../errors.ts'
import { formatDate, formatMoney, PAYMENT_METHODS } from '../format.ts'

const ACTIONS: Record<AdminAction, { label: string; icon: LucideIcon; danger?: boolean }> = {
  ship: { label: 'Ship', icon: Truck },
  delivered: { label: 'Delivered', icon: PackageCheck },
  'delivery-failed': { label: 'Delivery failed', icon: PackageX, danger: true },
  cancel: { label: 'Cancel', icon: Ban, danger: true },
}

// The same rules as in the backend, which checks them again.
function nextActions(order: Order): AdminAction[] {
  if (order.status === 'CANCELLED') return []
  if (!order.shipment) return ['cancel']
  if (order.shipment.status === 'PREPARING') return ['ship', 'cancel']
  if (order.shipment.status === 'SHIPPING') return ['delivered', 'delivery-failed']
  return []
}

export default function AdminOrdersPage() {
  const [orders, setOrders] = useState<Page<AdminOrder> | null>(null)
  const [page, setPage] = useState(0)
  const [version, setVersion] = useState(0)
  const [returning, setReturning] = useState<Order | null>(null)

  useEffect(() => {
    let ignore = false
    getAllOrders(page, 10)
      .then((result) => {
        if (!ignore) setOrders(result)
      })
      .catch(showError)
    return () => {
      ignore = true
    }
  }, [page, version])

  const reload = () => setVersion((value) => value + 1)

  async function run(id: number, action: () => Promise<Order>) {
    try {
      await action()
      toast.success(`Order #${id} updated`)
    } finally {
      // Also after an error: the order may have changed in the meantime.
      reload()
    }
  }

  const refreshButton = (
    <Button variant="secondary" onClick={reload}>
      <RefreshCw size={16} aria-hidden /> Refresh
    </Button>
  )

  return (
    <Card title="Orders" action={refreshButton}>
      {orders?.items.length === 0 && <p className="text-slate-500">No orders yet.</p>}
      {orders && orders.items.length > 0 && (
        <Table
          head={
            <>
              <th>Order</th>
              <th>Items</th>
              <th>Deliver to</th>
              <th className="text-right">Total</th>
              <th>Status</th>
              <th>Next step</th>
            </>
          }
        >
          {orders.items.map(({ order, customerEmail }) => (
            <tr key={order.id} className="align-top">
              <td className="whitespace-nowrap">
                <p className="font-medium">#{order.id}</p>
                <p className="text-sm text-slate-500">{formatDate(order.createdAt)}</p>
              </td>
              <td className="min-w-48 text-sm">
                {order.items.map((item) => (
                  <p key={item.productId}>
                    {item.quantity} × {item.name}
                  </p>
                ))}
              </td>
              <td className="min-w-52 text-sm">
                <p className="font-medium">
                  {order.recipient.name} · {order.recipient.phone}
                </p>
                <p>{order.recipient.address}</p>
                <p className="text-slate-500">{customerEmail}</p>
              </td>
              <td className="text-right whitespace-nowrap">
                <p className="font-medium">{formatMoney(order.totalAmount)}</p>
                <p className="text-sm text-slate-500">{PAYMENT_METHODS[order.paymentMethod]}</p>
              </td>
              <td>
                <OrderBadges order={order} />
              </td>
              <td>
                <div className="flex flex-col items-start gap-2 whitespace-nowrap *:w-full">
                  {nextActions(order).map((action) => {
                    const { label, icon: Icon, danger } = ACTIONS[action]
                    return (
                      <ActionButton
                        key={action}
                        variant={danger ? 'danger' : 'primary'}
                        onAction={async () => {
                          if (action === 'cancel' && !window.confirm(`Cancel order #${order.id}?`)) return
                          await run(order.id, () => moveOrder(order.id, action))
                        }}
                      >
                        <Icon size={16} aria-hidden /> {label}
                      </ActionButton>
                    )
                  })}
                  {order.shipment?.status === 'RETURNING' && (
                    <Button onClick={() => setReturning(order)}>
                      <Undo2 size={16} aria-hidden /> Goods are back
                    </Button>
                  )}
                </div>
              </td>
            </tr>
          ))}
        </Table>
      )}
      {orders && <Pager page={page} totalPages={orders.totalPages} onChange={setPage} />}
      {returning && (
        <Modal title={`Return of order #${returning.id}`} onClose={() => setReturning(null)}>
          <ReturnForm
            order={returning}
            onSubmit={async (items) => {
              await run(returning.id, () => receiveReturn(returning.id, items))
              setReturning(null)
            }}
          />
        </Modal>
      )}
    </Card>
  )
}

interface ReturnFormProps {
  order: Order
  onSubmit: (items: { productId: number; goodQuantity: number }[]) => Promise<void>
}

// Only the good items go back to the stock.
function ReturnForm({ order, onSubmit }: ReturnFormProps) {
  const [good, setGood] = useState<Record<number, number>>(() =>
    Object.fromEntries(order.items.map((item) => [item.productId, item.quantity])),
  )

  return (
    <div className="flex flex-col gap-3">
      <p>How many can be sold again?</p>
      {order.items.map((item) => (
        <label key={item.productId} className="flex items-center gap-3">
          <select
            className="rounded-md border border-slate-300 bg-white px-2 py-1"
            value={good[item.productId]}
            onChange={(event) => setGood({ ...good, [item.productId]: Number(event.target.value) })}
          >
            {Array.from({ length: item.quantity + 1 }, (_, count) => (
              <option key={count}>{count}</option>
            ))}
          </select>
          of {item.quantity} {item.name}
        </label>
      ))}
      <ActionButton
        className="mt-3"
        onAction={() =>
          onSubmit(order.items.map(({ productId }) => ({ productId, goodQuantity: good[productId] })))
        }
      >
        Put back in stock
      </ActionButton>
    </div>
  )
}
