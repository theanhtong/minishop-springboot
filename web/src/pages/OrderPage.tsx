import { useCallback, useEffect, useState } from 'react'
import { useParams } from 'react-router'
import { toast } from 'sonner'
import { ApiError, cancelOrder, getOrder, type Order } from '../api.ts'
import ActionButton from '../components/ActionButton.tsx'
import Card from '../components/Card.tsx'
import PaymentBox from '../components/PaymentBox.tsx'
import ProductIcon from '../components/ProductIcon.tsx'
import { OrderBadges } from '../components/StatusBadge.tsx'
import Table from '../components/Table.tsx'
import TextLink from '../components/TextLink.tsx'
import { formatDate, formatMoney, PAYMENT_METHODS } from '../format.ts'

const REFRESH_INTERVAL = 5000

function canStillChange(order: Order): boolean {
  if (order.status === 'CANCELLED') return false
  return order.shipment?.status !== 'DELIVERED'
}

export default function OrderPage() {
  const id = Number(useParams().id)
  const [order, setOrder] = useState<Order | null>(null)
  const [error, setError] = useState<string | null>(null)
  const active = order === null || canStillChange(order)

  const load = useCallback(() => getOrder(id).then(setOrder), [id])

  useEffect(() => {
    load().catch((reason: Error) => setError(reason.message))
  }, [load])

  // The payment and the delivery change the order from outside, so look again from time to time.
  useEffect(() => {
    if (!active || error) return
    const timer = setInterval(() => {
      // A failed refresh is not a problem, the next one comes soon.
      load().catch((reason: unknown) => {
        if (!(reason instanceof ApiError)) throw reason
      })
    }, REFRESH_INTERVAL)
    return () => clearInterval(timer)
  }, [load, active, error])

  if (error && !order) {
    return (
      <p>
        {error}. <TextLink to="/orders">Back to my orders</TextLink>
      </p>
    )
  }
  if (!order) return null

  const waitsForTransfer = order.status === 'PENDING' && order.paymentMethod === 'BANK_TRANSFER'
  const canCancel = order.status !== 'CANCELLED' && (!order.shipment || order.shipment.status === 'PREPARING')

  async function handleCancel() {
    if (!window.confirm(`Cancel order #${id}?`)) return
    setOrder(await cancelOrder(id))
    toast.success(`Order #${id} cancelled`)
  }

  return (
    <>
      <Card title={`Order #${order.id}`}>
        <div className="mb-4 flex flex-wrap items-center gap-3">
          <OrderBadges order={order} />
          <span className="text-sm text-slate-500">{formatDate(order.createdAt)}</span>
        </div>
        <Table
          head={
            <>
              <th>Product</th>
              <th className="hidden sm:table-cell text-right">Price</th>
              <th className="text-right">Qty</th>
              <th className="text-right">Subtotal</th>
            </>
          }
        >
          {order.items.map((item) => (
            <tr key={item.productId}>
              <td>
                <span className="flex items-center gap-3 font-medium">
                  <ProductIcon name={item.name} size={24} /> {item.name}
                </span>
              </td>
              <td className="hidden sm:table-cell text-right whitespace-nowrap">{formatMoney(item.unitPrice)}</td>
              <td className="text-right">{item.quantity}</td>
              <td className="text-right whitespace-nowrap">{formatMoney(item.subtotal)}</td>
            </tr>
          ))}
          <tr className="font-semibold">
            <td>Total</td>
            <td className="hidden sm:table-cell" />
            <td />
            <td className="text-right whitespace-nowrap text-brand">{formatMoney(order.totalAmount)}</td>
          </tr>
        </Table>
      </Card>
      {waitsForTransfer && <PaymentBox order={order} onPaid={load} />}
      <Card title="Delivery">
        <dl className="grid gap-x-6 gap-y-3 sm:grid-cols-2 [&_dt]:text-sm [&_dt]:text-slate-500">
          <div>
            <dt>Recipient</dt>
            <dd>{order.recipient.name}</dd>
          </div>
          <div>
            <dt>Phone</dt>
            <dd>{order.recipient.phone}</dd>
          </div>
          <div>
            <dt>Address</dt>
            <dd>{order.recipient.address}</dd>
          </div>
          <div>
            <dt>Payment</dt>
            <dd>{PAYMENT_METHODS[order.paymentMethod]}</dd>
          </div>
        </dl>
        {canCancel && (
          <ActionButton variant="danger" className="mt-4" onAction={handleCancel}>
            Cancel order
          </ActionButton>
        )}
      </Card>
    </>
  )
}
