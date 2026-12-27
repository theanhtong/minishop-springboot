import { ChevronRight } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { getOrders, type OrderSummary, type Page } from '../api.ts'
import Card from '../components/Card.tsx'
import Pager from '../components/Pager.tsx'
import StatusBadge from '../components/StatusBadge.tsx'
import Table from '../components/Table.tsx'
import { showError } from '../errors.ts'
import { formatDate, formatMoney, PAYMENT_METHODS } from '../format.ts'

export default function OrdersPage() {
  const [orders, setOrders] = useState<Page<OrderSummary> | null>(null)
  const [page, setPage] = useState(0)

  useEffect(() => {
    let ignore = false
    getOrders(page, 10)
      .then((result) => {
        if (!ignore) setOrders(result)
      })
      .catch(showError)
    return () => {
      ignore = true
    }
  }, [page])

  return (
    <Card title="My orders">
      {orders?.items.length === 0 && <p className="text-slate-500">You have no orders yet.</p>}
      {orders && orders.items.length > 0 && (
        <Table
          head={
            <>
              <th>Order</th>
              <th className="hidden sm:table-cell">Date</th>
              <th className="hidden sm:table-cell">Payment</th>
              <th>Status</th>
              <th className="text-right">Total</th>
              <th aria-label="Open" />
            </>
          }
        >
          {orders.items.map((order) => (
            <tr key={order.id} className="relative whitespace-nowrap hover:bg-emerald-50">
              <td className="font-medium">
                {/* The link covers the whole row. */}
                <Link to={`/orders/${order.id}`} className="after:absolute after:inset-0">
                  #{order.id}
                </Link>
              </td>
              <td className="hidden sm:table-cell text-slate-500">{formatDate(order.createdAt)}</td>
              <td className="hidden sm:table-cell">{PAYMENT_METHODS[order.paymentMethod]}</td>
              <td>
                <StatusBadge status={order.status} />
              </td>
              <td className="text-right font-medium">{formatMoney(order.totalAmount)}</td>
              <td className="w-8 text-slate-400">
                <ChevronRight size={18} aria-hidden />
              </td>
            </tr>
          ))}
        </Table>
      )}
      {orders && <Pager page={page} totalPages={orders.totalPages} onChange={setPage} />}
    </Card>
  )
}
